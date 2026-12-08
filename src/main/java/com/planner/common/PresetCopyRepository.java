package com.planner.common;

import org.springframework.data.jpa.repository.JpaRepository;

// preset_copies 표에서 읽고 쓰는 창구
public interface PresetCopyRepository extends JpaRepository<PresetCopy, Long> {

    // 이 회원이 이 종류의 기본 목록을 이미 받았는지
    boolean existsByUserIdAndKind(Long userId, String kind);

    // 이 회원이 이 종류의 표시를 몇 줄 가졌는지 (자동 테스트가 "한 번만 복사됐다"를 확인할 때 쓴다)
    long countByUserIdAndKind(Long userId, String kind);

}
