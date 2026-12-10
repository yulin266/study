package com.sky.controller.admin;

import com.sky.result.Result;
import com.sky.service.ShopStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@RestController("adminShopController")
@RequestMapping("/admin/shop")
@Slf4j
@RequiredArgsConstructor
public class ShopController {

    private final ShopStatusService shopStatusService;

    @PutMapping("/{status}")
    public Result<String> setStatus(@PathVariable Integer status) {
        log.info("设置营业状态：{}", status);
        shopStatusService.setStatus(status);
        return Result.success();
    }

    @GetMapping("/status")
    public Result<Integer> getStatus() {
        return Result.success(shopStatusService.getStatus());
    }
}
