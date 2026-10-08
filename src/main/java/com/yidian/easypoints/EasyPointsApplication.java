package com.yidian.easypoints;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

// 易积分系统后端入口：Mapper 接口集中注册于 mapper，配置属性类按模块分散扫描
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
@MapperScan("com.yidian.easypoints.mapper")
public class EasyPointsApplication {

    public static void main(String[] args) {
        SpringApplication.run(EasyPointsApplication.class, args);
    }
}
