package com.yidian.easypoints.tools;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// BCrypt 哈希生成器（一次性实施工具：生成种子管理员密码与登录哑校验哈希后回填源码/SQL）
public final class BcryptHashGenerator {

    private BcryptHashGenerator() {}

    // 输出若干独立生成的 admin123 哈希（各条独立生成，避免同哈希撞库扩散）
    public static void main(String[] args) {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        for (int i = 0; i < 3; i++) {
            System.out.println("admin123#" + (i + 1) + " = " + encoder.encode("admin123"));
        }
        // 哑校验哈希（随机字符串，仅用于等时化比较，不是任何真实密码）
        System.out.println("dummy = " + encoder.encode("easypoints-dummy-" + System.nanoTime()));
    }
}
