package com.tox.tox.pets.config;

import com.tox.tox.pets.model.Users;
import com.tox.tox.pets.service.IUsersService;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * 初始化管理员账号
 * 仅在配置初始密码且没有管理员时创建账号。
 */
@Component
public class AdminInitializer implements CommandLineRunner {

    @Autowired
    private IUsersService usersService;

    @Value("${ADMIN_BOOTSTRAP_PASSWORD:}")
    private String bootstrapPassword;

    @Override
    public void run(String... args) throws Exception {
        if (bootstrapPassword.isBlank()) {
            return;
        }

        // 检查是否已存在管理员
        long adminCount = usersService.count(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Users>()
                .eq("role", "ADMIN")
        );

        if (adminCount == 0) {
            Users admin = new Users();
            admin.setUsername("admin");
            admin.setPassword(BCrypt.hashpw(bootstrapPassword, BCrypt.gensalt()));
            admin.setRole("ADMIN");
            admin.setCreatedAt(OffsetDateTime.now());
            usersService.save(admin);
            System.out.println("管理员账号 admin 已初始化");
        }
    }
}
