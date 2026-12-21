package com.edumarket.core.models;

import java.util.List;

/** JSON body for creating a student segment from interest keywords. */
public record SegmentRequest(
        String name,
        List<String> interests,
        Long adminId   // optional; defaults to the first admin
) {
}
