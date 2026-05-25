package com.bidflow.auction.presentation.controller;

import com.bidflow.auction.service.WatchlistService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/auctions")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @PostMapping("/{id}/watch")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void watch(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        watchlistService.add(jwt.getSubject(), id);
    }

    @DeleteMapping("/{id}/watch")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unwatch(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        watchlistService.remove(jwt.getSubject(), id);
    }

    @PostMapping("/{id}/watch/toggle")
    public Map<String, Boolean> toggleWatch(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var userId = jwt.getSubject();
        if (watchlistService.isWatched(userId, id)) {
            watchlistService.remove(userId, id);
            return Map.of("watched", false);
        }
        watchlistService.add(userId, id);
        return Map.of("watched", true);
    }
}
