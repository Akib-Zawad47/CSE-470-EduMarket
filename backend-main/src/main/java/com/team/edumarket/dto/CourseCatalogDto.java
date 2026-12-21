package com.team.edumarket.dto;

import java.math.BigDecimal;

public interface CourseCatalogDto {
    Long getCourseId();
    String getTitle();
    String getDescription();
    String getLevel();
    BigDecimal getPrice();
    String getInstructorName();
    String getEarlyBirdCode();
    BigDecimal getEarlyBirdDiscount();
}
