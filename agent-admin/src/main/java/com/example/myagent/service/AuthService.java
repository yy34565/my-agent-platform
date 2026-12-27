package com.example.myagent.service;

import com.example.myagent.controller.AuthController.LoginResp;
import com.example.myagent.controller.AuthController.UserInfoResp;

/**
 * 认证服务：账号密码校验、JWT 签发、用户信息查询
 */
public interface AuthService {

    LoginResp login(String username, String password);

    UserInfoResp getUserInfo(Long userId);
}
