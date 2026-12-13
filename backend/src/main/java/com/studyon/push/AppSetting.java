package com.studyon.push;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 서버가 스스로 만들어 두는 설정 값 (이름 → 값) */
@Getter
@Entity
@Table(name = "app_settings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppSetting {

    @Id
    @Column(name = "setting_name", length = 64)
    private String name;

    @Column(name = "setting_value", nullable = false, columnDefinition = "TEXT")
    private String value;

    public AppSetting(String name, String value) {
        this.name = name;
        this.value = value;
    }
}
