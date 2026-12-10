package com.sky.service.impl;

import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.mapper.UserMapper;
import com.sky.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;

    /**
     * 微信小程序登录。
     * 课程原版会调用微信接口用 code 换 openid；离线环境没有网络，这里用 code 的 MD5 模拟一个稳定 openid，
     * 同一个 code 会登录到同一个用户，方便反复测试。
     */
    @Override
    public User wxLogin(UserLoginDTO userLoginDTO) {
        String code = userLoginDTO.getCode();
        if (code == null || code.isEmpty()) {
            throw new IllegalStateException("登录 code 不能为空");
        }
        String openid = "mock-" + DigestUtils.md5DigestAsHex(code.getBytes());

        User user = userMapper.getByOpenid(openid);
        if (user == null) {
            user = new User();
            user.setOpenid(openid);
            user.setName("微信用户-" + code);
            user.setCreateTime(LocalDateTime.now());
            userMapper.insert(user);
            log.info("新用户注册成功：{}", user.getId());
        }
        return user;
    }
}
