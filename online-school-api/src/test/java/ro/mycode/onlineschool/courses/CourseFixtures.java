package ro.mycode.onlineschool.courses;

import java.math.BigDecimal;
import java.time.Instant;
import ro.mycode.onlineschool.courses.dto.CourseRequest;
import ro.mycode.onlineschool.courses.dto.CourseResponse;
import ro.mycode.onlineschool.courses.model.Course;

public final class CourseFixtures {

    public static final Instant CREATED_AT = Instant.parse("2026-01-15T10:00:00Z");

    private CourseFixtures() {
    }

    public static CourseRequest javaRequest() {
        return new CourseRequest("Java Basics", "Syntax and tooling", new BigDecimal("100.00"), 5);
    }

    public static Course java(Long id) {
        return Course.builder()
                .id(id)
                .title("Java Basics")
                .description("Syntax and tooling")
                .price(new BigDecimal("100.00"))
                .capacity(5)
                .createdAt(CREATED_AT)
                .build();
    }

    public static Course spring(Long id) {
        return Course.builder()
                .id(id)
                .title("Spring Boot")
                .description("REST APIs")
                .price(new BigDecimal("250.00"))
                .capacity(20)
                .createdAt(CREATED_AT)
                .build();
    }

    public static CourseResponse javaResponse(Long id) {
        return new CourseResponse(id, "Java Basics", "Syntax and tooling",
                new BigDecimal("100.00"), 5, 5, CREATED_AT);
    }
}
