package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 系统用户（对应 system_users）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("system_users")
public class AdminUser extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;
    /** BCrypt 加密后的密码 */
    private String password;
    private String nickname;
    private String remark;
    private Long deptId;
    private String email;
    private String mobile;
    /** 0 保密, 1 男, 2 女 */
    private Integer sex;
    private String avatar;
    /** 0 正常, 1 停用 */
    private Integer status;
    private String loginIp;
    private LocalDateTime loginDate;
}
