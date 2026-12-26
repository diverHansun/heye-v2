package cn.heye.dto;

public record NotificationEvent(
        long recipient, String key, String title, String detail, String destination) {}
