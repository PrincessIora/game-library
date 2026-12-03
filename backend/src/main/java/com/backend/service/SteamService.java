package com.backend.service;


import com.backend.dto.AchievementDto;
import com.backend.dto.GameDetailsDto;
import com.backend.dto.SteamFriendLinkDto;
import com.backend.dto.SteamGameDto;
import com.backend.dto.SteamOwnedGameDto;
import com.backend.dto.SteamPlayerAchievementDto;
import com.backend.dto.SteamGameStatsResponse;
import com.backend.dto.SteamPlayerSummaryDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SteamService {

//    @Value("${steam.api.key}")
    private String steamApiKey = "A391E398D5DEB4C04C8B59E40BA00F4A";

    private final RestClient restClient;
    private final RestTemplate restTemplate = new RestTemplate();

    public SteamService(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder
                .build();
    }

    public List<SteamGameDto> searchGames(String term) {
        if (term == null || term.isBlank()) {
            throw new IllegalArgumentException(
                    "Search term is required"
            );
        }

        // The store's search page in JSON form. Unlike /api/storesearch
        // (capped at 10), it honours "count". category1=998 = games only.
        // Pass a URI, not a String: RestClient treats a String as a
        // template and encodes it again, turning "%20" into "%2520".
        URI uri = UriComponentsBuilder
                .fromUriString("https://store.steampowered.com/search/results/")
                .queryParam("term", term.trim())
                .queryParam("json", 1)
                .queryParam("count", SEARCH_RESULT_COUNT)
                .queryParam("category1", 998)
                .queryParam("l", "english")
                .queryParam("cc", "US")
                .build()
                .encode()
                .toUri();

        JsonNode response = restClient.get()
                .uri(uri)
                .retrieve()
                .body(JsonNode.class);

        List<SteamGameDto> games = new ArrayList<>();

        if (response == null || !response.path("items").isArray()) {
            return games;
        }

        for (JsonNode item : response.get("items")) {
            String name = item.path("name").asText("");
            // Items carry no ID field; the App ID is in the image URL.
            Matcher id = APP_ID_IN_URL.matcher(item.path("logo").asText(""));

            if (id.find() && !name.isBlank()) {
                long appId = Long.parseLong(id.group(1));
                games.add(new SteamGameDto(appId, name, headerImageUrl(appId)));
            }
        }

        return games;
    }

    private static final int SEARCH_RESULT_COUNT = 50;
    private static final Pattern APP_ID_IN_URL = Pattern.compile("/apps/(\\d+)/");

    public GameDetailsDto getGameDetails(long appId) {
        if (appId <= 0) {
            throw new IllegalArgumentException(
                    "A valid Steam App ID is required");
        }

        URI url = UriComponentsBuilder
                .fromUriString(
                        "https://store.steampowered.com/api/appdetails")
                .queryParam("appids", appId)
                .queryParam("l", "english")
                .queryParam("cc", "US")
                .build()
                .encode()
                .toUri();

        JsonNode response = restClient.get()
                .uri(url)
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            return null;
        }

        // Steam wraps the result under the App ID key.
        JsonNode appResult = response.path(String.valueOf(appId));

        if (!appResult.path("success").asBoolean(false)) {
            return null;
        }

        JsonNode data = appResult.path("data");

        String name = data.path("name").asText("");
        String description =
                data.path("short_description").asText("");
        String headerArtworkUrl =
                data.path("header_image").asText("");

        String developer = joinArray(data.path("developers"));
        String publisher = joinArray(data.path("publishers"));
        String genres = joinGenreNames(data.path("genres"));
        String platforms = joinPlatforms(data.path("platforms"));

        LocalDate releaseDate = parseReleaseDate(
                data.path("release_date").path("date").asText("")
        );

        // price_overview is missing for free games and for games that
        // aren't sold in the US store (unreleased, delisted).
        JsonNode priceNode = data.path("price_overview");
        String price = null;
        String originalPrice = null;
        int discountPercent = 0;

        if (data.path("is_free").asBoolean(false)) {
            price = "Free to Play";
        } else if (priceNode.isObject()) {
            price = priceNode.path("final_formatted").asText("");
            discountPercent = priceNode.path("discount_percent").asInt(0);
            if (discountPercent > 0) {
                originalPrice = priceNode.path("initial_formatted").asText("");
            }
        }

        return new GameDetailsDto(
                name,
                description,
                headerArtworkUrl,
                releaseDate,
                developer,
                publisher,
                genres,
                platforms,
                price == null || price.isBlank() ? null : price,
                originalPrice == null || originalPrice.isBlank() ? null : originalPrice,
                discountPercent
        );
    }

    private String joinArray(JsonNode array) {
        if (!array.isArray()) {
            return "";
        }

        List<String> values = new ArrayList<>();

        for (JsonNode item : array) {
            String value = item.asText("");
            if (!value.isBlank()) {
                values.add(value);
            }
        }

        return String.join(", ", values);
    }

    private String joinGenreNames(JsonNode genresArray) {
        if (!genresArray.isArray()) {
            return "";
        }

        List<String> values = new ArrayList<>();

        for (JsonNode genre : genresArray) {
            String value = genre.path("description").asText("");
            if (!value.isBlank()) {
                values.add(value);
            }
        }

        return String.join(", ", values);
    }

    private String joinPlatforms(JsonNode platformsNode) {
        List<String> values = new ArrayList<>();

        if (platformsNode.path("windows").asBoolean(false)) {
            values.add("Windows");
        }
        if (platformsNode.path("mac").asBoolean(false)) {
            values.add("macOS");
        }
        if (platformsNode.path("linux").asBoolean(false)) {
            values.add("Linux");
        }

        return String.join(", ", values);
    }

    private LocalDate parseReleaseDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }

        String date = rawDate.trim();

        // Steam sometimes uses placeholders rather than actual dates.
        if (date.equalsIgnoreCase("Coming Soon")
                || date.equalsIgnoreCase("To be announced")
                || date.equalsIgnoreCase("TBA")
                || date.equalsIgnoreCase(" TBD")) {
            return null;
        }

        // Try Steam's common date format first.
        DateTimeFormatter[] formatters = {
                DateTimeFormatter.ofPattern(
                        "d MMM, yyyy",
                        java.util.Locale.ENGLISH
                ),
                DateTimeFormatter.ofPattern(
                        "MMM d, yyyy",
                        java.util.Locale.ENGLISH
                ),
                DateTimeFormatter.ISO_LOCAL_DATE
        };

        for (DateTimeFormatter formatter : formatters) {
            try {
                return LocalDate.parse(date, formatter);
            } catch (DateTimeParseException ignored) {
                // Try the next supported format.
            }
        }

        return null;
    }


    public List<AchievementDto> getAchievements(long appId) {
        String url = "https://api.steampowered.com/"
                + "ISteamUserStats/GetSchemaForGame/v2/"
                + "?key=" + steamApiKey
                + "&appid=" + appId
                + "&l=english";

        JsonNode response = restTemplate.getForObject(url, JsonNode.class);

        if (response == null) {
            return List.of();
        }

        JsonNode achievements = response
                .path("game")
                .path("availableGameStats")
                .path("achievements");

        List<AchievementDto> result = new ArrayList<>();

        for (JsonNode achievement : achievements) {
            result.add(new AchievementDto(
                    achievement.path("name").asText(""),
                    achievement.path("displayName").asText(""),
                    achievement.path("description").asText(""),
                    achievement.path("icon").asText(""),
                    achievement.path("icongray").asText(""),
                    achievement.path("hidden").asInt(0) == 1
            ));
        }

        return result;
    }

    // ---------------------------------------------------------------
    // Steam user / library (Steam Web API, needs the API key)
    // ---------------------------------------------------------------

    private static final Pattern STEAM_ID_64 = Pattern.compile("^7656\\d{13}$");
    private static final Pattern PROFILE_URL = Pattern.compile(
            "steamcommunity\\.com/(profiles|id)/([^/?#]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VANITY_NAME = Pattern.compile("^[A-Za-z0-9_-]{2,32}$");

    /**
     * Turns what a user pasted into a 64-bit Steam ID. Accepts a 17-digit ID,
     * a steamcommunity.com/profiles/<id> or /id/<name> URL, or a bare custom
     * URL name. Empty if it can't be resolved.
     */
    public Optional<String> resolveSteamId(String input) {
        String value = input == null ? "" : input.trim();

        Matcher url = PROFILE_URL.matcher(value);
        if (url.find()) {
            value = url.group(2);
            if (url.group(1).equalsIgnoreCase("profiles")) {
                return STEAM_ID_64.matcher(value).matches() ? Optional.of(value) : Optional.empty();
            }
        }

        if (STEAM_ID_64.matcher(value).matches()) {
            return Optional.of(value);
        }

        if (!VANITY_NAME.matcher(value).matches()) {
            return Optional.empty();
        }

        JsonNode response = getWebApi(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUser/ResolveVanityURL/v1/")
                .queryParam("key", steamApiKey)
                .queryParam("vanityurl", value));

        JsonNode result = response == null ? null : response.path("response");
        if (result == null || result.path("success").asInt(0) != 1) {
            return Optional.empty();
        }

        String steamId = result.path("steamid").asText("");
        return STEAM_ID_64.matcher(steamId).matches() ? Optional.of(steamId) : Optional.empty();
    }

    /** Empty if Steam has no profile with this ID. */
    public Optional<SteamPlayerSummaryDto> getPlayerSummary(String steamId) {
        JsonNode response = getWebApi(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUser/GetPlayerSummaries/v2/")
                .queryParam("key", steamApiKey)
                .queryParam("steamids", steamId));

        JsonNode players = response == null ? null : response.path("response").path("players");
        if (players == null || !players.isArray() || players.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(toSummary(players.get(0), steamId));
    }

    /**
     * Profiles for many Steam IDs, keyed by Steam ID. Steam takes at most
     * 100 IDs per call, so larger lists are fetched in batches. IDs Steam
     * doesn't know are simply missing from the result.
     */
    public Map<String, SteamPlayerSummaryDto> getPlayerSummaries(java.util.Collection<String> steamIds) {
        Map<String, SteamPlayerSummaryDto> result = new HashMap<>();
        List<String> ids = new ArrayList<>(steamIds);

        for (int start = 0; start < ids.size(); start += SUMMARIES_PER_CALL) {
            List<String> batch = ids.subList(start, Math.min(start + SUMMARIES_PER_CALL, ids.size()));
            JsonNode response = getWebApi(UriComponentsBuilder
                    .fromUriString("https://api.steampowered.com/ISteamUser/GetPlayerSummaries/v2/")
                    .queryParam("key", steamApiKey)
                    .queryParam("steamids", String.join(",", batch)));

            JsonNode players = response == null ? null : response.path("response").path("players");
            if (players == null || !players.isArray()) continue;

            for (JsonNode p : players) {
                String id = p.path("steamid").asText("");
                if (!id.isBlank()) result.put(id, toSummary(p, id));
            }
        }
        return result;
    }

    /**
     * A Steam user's friends. Empty when their friends list is private:
     * Steam answers that with 401 Unauthorized, which here does not mean
     * the API key was rejected.
     */
    public Optional<List<SteamFriendLinkDto>> getFriendList(String steamId) {
        URI uri = UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUser/GetFriendList/v1/")
                .queryParam("key", steamApiKey)
                .queryParam("steamid", steamId)
                .queryParam("relationship", "friend")
                .build().encode().toUri();

        JsonNode response;
        try {
            response = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            return Optional.empty();
        } catch (HttpClientErrorException.Forbidden e) {
            if (isKeyRejection(e)) throw keyRejected(e);
            return Optional.empty();
        } catch (org.springframework.web.client.RestClientException e) {
            throw new SteamApiException("Couldn't reach Steam right now. Please try again.", e);
        }

        JsonNode friends = response == null ? null : response.path("friendslist").path("friends");
        if (friends == null || !friends.isArray()) {
            // A public profile with no friends comes back as an empty object.
            return Optional.of(List.of());
        }

        List<SteamFriendLinkDto> result = new ArrayList<>();
        for (JsonNode f : friends) {
            String id = f.path("steamid").asText("");
            if (!STEAM_ID_64.matcher(id).matches()) continue;

            long since = f.path("friend_since").asLong(0);
            result.add(new SteamFriendLinkDto(id, since > 0 ? Instant.ofEpochSecond(since) : null));
        }
        return Optional.of(result);
    }

    private static final int SUMMARIES_PER_CALL = 100;

    private static SteamPlayerSummaryDto toSummary(JsonNode p, String fallbackId) {
        return new SteamPlayerSummaryDto(
                p.path("steamid").asText(fallbackId),
                p.path("personaname").asText(""),
                p.path("avatarfull").asText(""),
                p.path("profileurl").asText(""),
                p.path("communityvisibilitystate").asInt(1) == 3);
    }

    /** True for a well-formed 64-bit Steam ID. */
    public static boolean isSteamId(String value) {
        return value != null && STEAM_ID_64.matcher(value).matches();
    }

    /**
     * The games a Steam user owns. Empty if the user's "Game details" privacy
     * setting hides them: Steam then returns an empty response object rather
     * than an error.
     */
    public Optional<List<SteamOwnedGameDto>> getOwnedGames(String steamId) {
        JsonNode response = getWebApi(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/")
                .queryParam("key", steamApiKey)
                .queryParam("steamid", steamId)
                .queryParam("include_appinfo", 1)
                .queryParam("include_played_free_games", 1));

        JsonNode result = response == null ? null : response.path("response");
        if (result == null || !result.has("game_count")) {
            return Optional.empty();
        }

        List<SteamOwnedGameDto> games = new ArrayList<>();
        for (JsonNode g : result.path("games")) {
            long appId = g.path("appid").asLong(0);
            if (appId <= 0) continue;

            games.add(new SteamOwnedGameDto(
                    appId,
                    g.path("name").asText("App " + appId),
                    g.path("playtime_forever").asInt(0),
                    g.path("playtime_2weeks").asInt(0)));
        }
        return Optional.of(games);
    }

    // ---------------------------------------------------------------
    // Achievements & stats per player / per game
    // ---------------------------------------------------------------

    /**
     * Share of all players who unlocked each achievement, keyed by apiName.
     * Public endpoint (no key). Empty when the game has no achievements.
     */
    public Map<String, Double> getGlobalAchievementPercentages(long appId) {
        JsonNode response = getWebApiOrNull(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUserStats/GetGlobalAchievementPercentagesForApp/v2/")
                .queryParam("gameid", appId));

        Map<String, Double> percentages = new HashMap<>();
        if (response == null) return percentages;

        for (JsonNode a : response.path("achievementpercentages").path("achievements")) {
            String name = a.path("name").asText("");
            // v2 sends the percent as a string ("68.7"); tolerate a number too.
            double percent = a.path("percent").isNumber()
                    ? a.path("percent").asDouble()
                    : parseDouble(a.path("percent").asText(""));
            if (!name.isBlank() && !Double.isNaN(percent)) {
                percentages.put(name, percent);
            }
        }
        return percentages;
    }

    /**
     * A player's unlocks for one game. Empty when Steam won't share them:
     * it answers 403 "Profile is not public" both when the account's game
     * details are private and when the account doesn't own the game.
     */
    public Optional<List<SteamPlayerAchievementDto>> getPlayerAchievements(String steamId, long appId) {
        JsonNode response = getWebApiOrNull(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUserStats/GetPlayerAchievements/v1/")
                .queryParam("key", steamApiKey)
                .queryParam("steamid", steamId)
                .queryParam("appid", appId));

        JsonNode stats = response == null ? null : response.path("playerstats");
        if (stats == null || !stats.path("success").asBoolean(false)) {
            return Optional.empty();
        }

        List<SteamPlayerAchievementDto> result = new ArrayList<>();
        for (JsonNode a : stats.path("achievements")) {
            String apiName = a.path("apiname").asText("");
            if (apiName.isBlank()) continue;

            boolean achieved = a.path("achieved").asInt(0) == 1;
            long unlock = a.path("unlocktime").asLong(0);
            result.add(new SteamPlayerAchievementDto(
                    apiName, achieved, achieved && unlock > 0 ? Instant.ofEpochSecond(unlock) : null));
        }
        return Optional.of(result);
    }

    /**
     * A player's stats for one game, with display names from the game's
     * schema. Stats without a display name are internal counters and are
     * left out. Empty when Steam won't share them (not owned / private).
     */
    public Optional<List<SteamGameStatsResponse.Stat>> getUserStatsForGame(String steamId, long appId) {
        JsonNode response = getWebApiOrNull(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUserStats/GetUserStatsForGame/v2/")
                .queryParam("key", steamApiKey)
                .queryParam("steamid", steamId)
                .queryParam("appid", appId));

        JsonNode playerStats = response == null ? null : response.path("playerstats");
        if (playerStats == null || !playerStats.has("steamID")) {
            return Optional.empty();
        }

        Map<String, String> displayNames = getStatDisplayNames(appId);

        List<SteamGameStatsResponse.Stat> stats = new ArrayList<>();
        for (JsonNode st : playerStats.path("stats")) {
            String name = st.path("name").asText("");
            String displayName = displayNames.get(name);
            if (displayName == null || displayName.isBlank()) continue;

            stats.add(new SteamGameStatsResponse.Stat(name, displayName, st.path("value").asDouble(0)));
        }
        return Optional.of(stats);
    }

    private Map<String, String> getStatDisplayNames(long appId) {
        JsonNode response = getWebApiOrNull(UriComponentsBuilder
                .fromUriString("https://api.steampowered.com/ISteamUserStats/GetSchemaForGame/v2/")
                .queryParam("key", steamApiKey)
                .queryParam("appid", appId)
                .queryParam("l", "english"));

        Map<String, String> names = new HashMap<>();
        if (response == null) return names;

        for (JsonNode st : response.path("game").path("availableGameStats").path("stats")) {
            String displayName = st.path("displayName").asText("").trim();
            if (!displayName.isEmpty()) {
                names.put(st.path("name").asText(""), displayName);
            }
        }
        return names;
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Steam's standard header art; used until store details are fetched. */
    public static String headerImageUrl(long appId) {
        return "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/"
                + appId + "/header.jpg";
    }

    private JsonNode getWebApi(UriComponentsBuilder uri) {
        try {
            return restClient.get()
                    .uri(uri.build().encode().toUri())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            throw keyRejected(e);
        } catch (HttpClientErrorException.Forbidden e) {
            // Steam uses 403 both for a bad key and for "not public"/"no
            // stats". Callers that expect the latter use getWebApiOrNull.
            throw isKeyRejection(e) ? keyRejected(e) : new SteamForbiddenException(e);
        } catch (HttpClientErrorException.BadRequest e) {
            throw new SteamForbiddenException(e);
        } catch (org.springframework.web.client.RestClientException e) {
            throw new SteamApiException("Couldn't reach Steam right now. Please try again.", e);
        }
    }

    // For endpoints where 400/403 is an ordinary answer ("not owned",
    // "profile not public", "no achievements"): null instead of an error.
    // A rejected API key or a Steam outage still throws.
    private JsonNode getWebApiOrNull(UriComponentsBuilder uri) {
        try {
            return getWebApi(uri);
        } catch (SteamForbiddenException e) {
            return null;
        }
    }

    // Steam's bad-key 403 is an HTML page asking you to verify your key;
    // the "not public"/"no stats" 403s are small JSON bodies.
    private static boolean isKeyRejection(HttpClientErrorException e) {
        return e.getResponseBodyAsString().contains("verify your key");
    }

    private static SteamApiException keyRejected(Exception e) {
        return new SteamApiException(
                "Steam rejected the API key. Check the Steam API key in the backend.", e);
    }

    /** Steam answered 400/403 for a reason other than the API key. */
    public static class SteamForbiddenException extends SteamApiException {
        public SteamForbiddenException(Throwable cause) {
            super("Steam won't share that information for this account.", cause);
        }
    }

    /** Steam itself failed (bad key, outage); mapped to 502 Bad Gateway. */
    public static class SteamApiException extends RuntimeException {
        public SteamApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
