package com.hmdp.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UserProfileDTO {
    private Long id;
    private String phone;
    private String nickName;
    private String icon;
    private LocalDateTime createTime;
}
