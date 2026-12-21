package com.team.edumarket.controller;

import com.team.edumarket.dto.CreateSocialPostRequest;
import com.team.edumarket.dto.SocialPostDto;
import com.team.edumarket.service.SocialPostService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/social-posts")
@CrossOrigin(origins = "http://localhost:5173")
public class SocialPostController {

    private final SocialPostService socialPostService;

    public SocialPostController(SocialPostService socialPostService) {
        this.socialPostService = socialPostService;
    }

    @GetMapping
    public ResponseEntity<List<SocialPostDto>> listPosts() {
        return ResponseEntity.ok(socialPostService.getAllPosts());
    }

    @PostMapping
    public ResponseEntity<List<SocialPostDto>> createPosts(@RequestBody CreateSocialPostRequest request) {
        return ResponseEntity.ok(socialPostService.createMultiChannelPost(request));
    }

    @PutMapping("/{postId}/publish")
    public ResponseEntity<List<SocialPostDto>> publishNow(@PathVariable Long postId) {
        return ResponseEntity.ok(socialPostService.publishPostNow(postId));
    }

    @DeleteMapping("/{postId}")
    public ResponseEntity<List<SocialPostDto>> deletePost(@PathVariable Long postId) {
        return ResponseEntity.ok(socialPostService.deletePost(postId));
    }
}
