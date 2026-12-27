package com.example.myagent.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.controller.AuthController.LoginResp;
import com.example.myagent.controller.AuthController.UserInfoResp;
import com.example.myagent.domain.AdminUser;
import com.example.myagent.mapper.AdminUserMapper;
import com.example.myagent.service.AuthService;
import com.example.myagent.util.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 认证服务实现：BCrypt 校验 system_users 密码，签发 Hutool JWT。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AdminUserMapper userMapper;
    private final JwtTokenUtil jwtTokenUtil;

    @Override
    public LoginResp login(String username, String password) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new ServiceException(400, "用户名和密码不能为空");
        }
        AdminUser user = userMapper.selectOne(Wrappers.<AdminUser>lambdaQuery()
                .eq(AdminUser::getUsername, username.trim()));
        if (user == null || !BCrypt.checkpw(password, user.getPassword())) {
            throw new ServiceException(401, "账号或密码错误");
        }
        if (Integer.valueOf(1).equals(user.getStatus())) {
            throw new ServiceException(403, "账号已停用");
        }
        String token = jwtTokenUtil.generateToken(user.getId(), user.getUsername());
        AdminUser update = new AdminUser();
        update.setId(user.getId());
        update.setLoginDate(LocalDateTime.now());
        userMapper.updateById(update);
        return new LoginResp(token, user.getId(), user.getUsername(), user.getNickname());
    }

    @Override
    public UserInfoResp getUserInfo(Long userId) {
        AdminUser user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw new ServiceException(401, "用户不存在或已删除");
        }
        return new UserInfoResp(user.getId(), user.getUsername(), user.getNickname());
    }
}
