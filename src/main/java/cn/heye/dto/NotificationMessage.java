package cn.heye.dto;

public record NotificationMessage(
        long id, String title, String detail, String time, boolean seen) {}
