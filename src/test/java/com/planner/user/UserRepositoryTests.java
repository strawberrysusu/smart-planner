package com.planner.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

// users 표에 넣고 찾는 것만 확인한다. 메모리 속 DB(H2)를 쓰고, 테스트가 끝나면 넣은 것은 사라진다
@DataJpaTest
class UserRepositoryTests {

    @Autowired
    private UserRepository userRepository;

    @Test
    void findsSavedUserByEmail() {
        userRepository.save(new User("repo@example.com", "hash-value", "저장소"));

        assertThat(userRepository.findByEmail("repo@example.com")).isPresent();
        assertThat(userRepository.findByEmail("nobody@example.com")).isEmpty();
    }

    @Test
    void tellsWhetherEmailExists() {
        userRepository.save(new User("exists@example.com", "hash-value", "있음"));

        assertThat(userRepository.existsByEmail("exists@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("nobody@example.com")).isFalse();
    }

    @Test
    void fillsIdAndCreatedAt() {
        User saved = userRepository.save(new User("id@example.com", "hash-value", "번호"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
    }

}
