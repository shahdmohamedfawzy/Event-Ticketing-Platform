package com.team23.eventticketing.user.dto;

import java.util.List;

public class UserActivityFeedResponse {

    private Long userId;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private List<UserActivityDTO> activities;

    public UserActivityFeedResponse() {}

    private UserActivityFeedResponse(Builder builder) {
        this.userId = builder.userId;
        this.page = builder.page;
        this.size = builder.size;
        this.totalElements = builder.totalElements;
        this.totalPages = builder.totalPages;
        this.activities = builder.activities;
    }

    public Long getUserId() {
        return userId;
    }

    public int getPage() {
        return page;
    }

    public int getSize() {
        return size;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public List<UserActivityDTO> getActivities() {
        return activities;
    }
    public List<UserActivityDTO> getContent() {
        return activities;
    }


    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long userId;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private List<UserActivityDTO> activities;

        public Builder userId(Long userId) {
            this.userId = userId;
            return this;
        }

        public Builder page(int page) {
            this.page = page;
            return this;
        }

        public Builder size(int size) {
            this.size = size;
            return this;
        }

        public Builder totalElements(long totalElements) {
            this.totalElements = totalElements;
            return this;
        }

        public Builder totalPages(int totalPages) {
            this.totalPages = totalPages;
            return this;
        }

        public Builder activities(List<UserActivityDTO> activities) {
            this.activities = activities;
            return this;
        }

        public UserActivityFeedResponse build() {
            return new UserActivityFeedResponse(this);
        }
    }
}