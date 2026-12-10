package com.sky.controller.user;

import com.sky.result.Result;
import com.sky.service.ShopStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("userShopController")
@RequestMapping("/user/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopStatusService shopStatusService;

    @GetMapping("/status")
    public Result<Integer> getStatus() {
        return Result.success(shopStatusService.getStatus());
    }
}
