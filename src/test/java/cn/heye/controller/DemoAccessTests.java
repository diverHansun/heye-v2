package cn.heye.controller;

import static cn.heye.controller.AccountController.demoAccess;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemoAccessTests {
    @Test
    void dockerRequiresOptInAndLocalHostName() {
        String gateway = "172.18.0.1";
        assertThat(demoAccess("0.0.0.0", gateway, "localhost", false)).isFalse();
        assertThat(demoAccess("0.0.0.0", gateway, "localhost", true)).isTrue();
        assertThat(demoAccess("0.0.0.0", gateway, "127.0.0.1", true)).isTrue();
        assertThat(demoAccess("0.0.0.0", gateway, "shop.example", true)).isFalse();
        assertThat(demoAccess("192.0.2.1", gateway, "localhost", true)).isFalse();
        assertThat(demoAccess("127.0.0.1", gateway, "localhost", true)).isFalse();
    }
}
