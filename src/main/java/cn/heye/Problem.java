package cn.heye;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class Problem extends RuntimeException {
    final String back;
    Problem(String back, String message) {
        super(message);
        this.back = back;
    }
    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    static void require(boolean condition, String back, String message) {
        if (!condition) throw new Problem(back, message);
    }
}
