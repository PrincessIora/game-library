package com.backend.service;

import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.Genre;
import com.backend.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TimeToBeatEstimatorTest {

    private static Collection entry(String... genres) {
        Game game = new Game();
        game.setGenres(java.util.Arrays.stream(genres).map(Genre::new).toList());
        return new Collection(new User("alice", "pw"), game);
    }

    @Test
    void unknownWithoutGenres() {
        assertThat(TimeToBeatEstimator.estimateHours(List.of())).isNull();
        assertThat(TimeToBeatEstimator.estimateHours(List.of("Free to Play"))).isNull();
    }

    @Test
    void longestCoreGenreWins() {
        assertThat(TimeToBeatEstimator.estimateHours(List.of("Action", "RPG"))).isEqualTo(40);
    }

    @Test
    void indieAndCasualShortenTheEstimate() {
        assertThat(TimeToBeatEstimator.estimateHours(List.of("RPG", "Indie"))).isEqualTo(24);
        assertThat(TimeToBeatEstimator.estimateHours(List.of("Simulation", "Casual"))).isEqualTo(13);
        assertThat(TimeToBeatEstimator.estimateHours(List.of("Indie"))).isEqualTo(8);
        assertThat(TimeToBeatEstimator.estimateHours(List.of("casual"))).isEqualTo(6);
    }

    @Test
    void customHoursOverrideTheEstimate() {
        Collection c = entry("RPG");
        assertThat(TimeToBeatEstimator.hoursToBeat(c)).isEqualTo(40);

        c.setCustomHoursToBeat(70);
        assertThat(TimeToBeatEstimator.hoursToBeat(c)).isEqualTo(70);
    }

    @Test
    void remainingSubtractsPlaytimeAndNeverGoesNegative() {
        Collection c = entry("Action"); // 12 h
        c.setPlaytimeMinutes(180);
        assertThat(TimeToBeatEstimator.hoursRemaining(c)).isEqualTo(9.0);

        c.setPlaytimeMinutes(60 * 50);
        assertThat(TimeToBeatEstimator.hoursRemaining(c)).isZero();

        assertThat(TimeToBeatEstimator.hoursRemaining(entry())).isNull();
    }
}
