package com.backend.service;

import com.backend.dto.PlayNextResponse;
import com.backend.dto.PlayNextResponse.Suggestion;
import com.backend.entity.Collection;
import com.backend.entity.Genre;
import com.backend.entity.User;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GoalRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * "What should I play next?" Picks from games in the collection that
 * aren't finished yet, at random but weighted towards games the user is
 * more likely to enjoy finishing:
 *  - already started (PLAYING)            x2.5
 *  - has an open completion goal          x2
 *  - in one of the user's top 3 genres    x1.5
 *  - under 10 hours left to beat          x1.3
 * Each boost that applied is returned as a reason for the pick.
 */
@Service
public class PlayNextService {

    static final int ALTERNATIVES = 3;
    private static final int TOP_GENRES = 3;
    private static final double QUICK_HOURS = 10;

    private final CollectionRepository collectionRepository;
    private final GoalRepository goalRepository;
    private final CollectionService collectionService;
    private final UserService userService;
    private final RandomGenerator random;

    @Autowired
    public PlayNextService(
            CollectionRepository collectionRepository,
            GoalRepository goalRepository,
            CollectionService collectionService,
            UserService userService) {
        this(collectionRepository, goalRepository, collectionService, userService, new Random());
    }

    // For tests: a seeded generator makes picks repeatable.
    PlayNextService(
            CollectionRepository collectionRepository,
            GoalRepository goalRepository,
            CollectionService collectionService,
            UserService userService,
            RandomGenerator random) {
        this.collectionRepository = collectionRepository;
        this.goalRepository = goalRepository;
        this.collectionService = collectionService;
        this.userService = userService;
        this.random = random;
    }

    /**
     * @param maxHours        only games with at most this many hours left (null = any length)
     * @param genre           only games in this genre (null = any)
     * @param includeStarted  include games already marked PLAYING
     * @param includeWishlist include games on the wishlist (not owned or borrowed)
     * @param exclude         collection entry ids to skip, e.g. ones just rerolled away from
     */
    @Transactional(readOnly = true)
    public PlayNextResponse suggest(
            String username,
            Integer maxHours,
            String genre,
            boolean includeStarted,
            boolean includeWishlist,
            Set<Integer> exclude) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        if (maxHours != null && maxHours < 1) {
            throw new IllegalArgumentException("Hours available must be at least 1");
        }

        List<Collection> all = collectionRepository.findAllWithGameByUserId(user.getId());
        Set<String> topGenres = topGenres(all);
        Set<Integer> goalGameIds = new HashSet<>(goalRepository.findActiveGoalGameIds(user.getId()));
        String genreFilter = genre == null || genre.isBlank() ? null : genre.trim();
        Set<Integer> skip = exclude == null ? Set.of() : exclude;

        List<Collection> candidates = all.stream()
                .filter(c -> c.getPlayStatus() != PlayStatus.PLAYED)
                .filter(c -> includeStarted || c.getPlayStatus() != PlayStatus.PLAYING)
                .filter(c -> includeWishlist || c.getOwnershipStatus() != OwnershipStatus.WANTED)
                .filter(c -> genreFilter == null || genresOf(c).stream().anyMatch(genreFilter::equalsIgnoreCase))
                .filter(c -> maxHours == null || fitsIn(c, maxHours))
                .toList();

        List<Weighted> pool = new ArrayList<>(candidates.stream()
                .filter(c -> !skip.contains(c.getId()))
                .map(c -> weigh(c, topGenres, goalGameIds, maxHours))
                .toList());

        // Everything was excluded: start over rather than come back empty.
        boolean cycled = false;
        if (pool.isEmpty() && !candidates.isEmpty()) {
            candidates.forEach(c -> pool.add(weigh(c, topGenres, goalGameIds, maxHours)));
            cycled = true;
        }

        List<Suggestion> picks = new ArrayList<>();
        while (!pool.isEmpty() && picks.size() < 1 + ALTERNATIVES) {
            Weighted chosen = draw(pool);
            pool.remove(chosen);
            picks.add(new Suggestion(collectionService.toResponse(chosen.entry()), chosen.reasons(),
                    TimeToBeatEstimator.hoursRemaining(chosen.entry())));
        }

        return new PlayNextResponse(
                picks.isEmpty() ? null : picks.get(0),
                picks.size() > 1 ? picks.subList(1, picks.size()) : List.of(),
                candidates.size(),
                cycled);
    }

    record Weighted(Collection entry, double weight, List<String> reasons) {}

    private Weighted weigh(Collection c, Set<String> topGenres, Set<Integer> goalGameIds, Integer maxHours) {
        double weight = 1;
        List<String> reasons = new ArrayList<>();

        if (c.getPlayStatus() == PlayStatus.PLAYING) {
            weight *= 2.5;
            reasons.add("You've already started it");
        }
        if (goalGameIds.contains(c.getGame().getId())) {
            weight *= 2;
            reasons.add("You have a goal for it");
        }
        Optional<String> favourite = genresOf(c).stream()
                .filter(g -> topGenres.contains(g.toLowerCase()))
                .findFirst();
        if (favourite.isPresent()) {
            weight *= 1.5;
            reasons.add(favourite.get() + " is one of your favourite genres");
        }

        Double left = TimeToBeatEstimator.hoursRemaining(c);
        if (left != null && left < QUICK_HOURS) {
            weight *= 1.3;
            reasons.add(left < 1 ? "You're nearly done with it" : "About " + Math.round(left) + " hours to beat");
        } else if (left != null && maxHours != null) {
            reasons.add("Fits in your " + maxHours + " hours");
        }

        if (c.getOwnershipStatus() == OwnershipStatus.BORROWED) {
            reasons.add("It's borrowed, so play it while you have it");
        }
        if (reasons.isEmpty()) {
            reasons.add("It's been waiting in your collection");
        }
        return new Weighted(c, weight, reasons);
    }

    private Weighted draw(List<Weighted> pool) {
        double total = pool.stream().mapToDouble(Weighted::weight).sum();
        double roll = random.nextDouble() * total;
        for (Weighted w : pool) {
            roll -= w.weight();
            if (roll < 0) return w;
        }
        return pool.get(pool.size() - 1);
    }

    // Games with no estimate are kept: we can't say they don't fit.
    private static boolean fitsIn(Collection c, int maxHours) {
        Double left = TimeToBeatEstimator.hoursRemaining(c);
        return left == null || left <= maxHours;
    }

    private static List<String> genresOf(Collection c) {
        return c.getGame().getGenres().stream().map(Genre::getName).toList();
    }

    // The user's most common genres across their whole collection.
    private static Set<String> topGenres(List<Collection> all) {
        Map<String, Long> counts = all.stream()
                .flatMap(c -> genresOf(c).stream())
                .collect(Collectors.groupingBy(String::toLowerCase, Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TOP_GENRES)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }
}
