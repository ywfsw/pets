package com.tox.tox.pets;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.rules.NamingStrategy;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.StandardEnvironment;

import java.util.Arrays;
import java.util.List;

/**
 * MyBatis-Plus 代码生成器
 * * @author tox (根据你的 pom.xml 自动设置)
 */
public class CodeGenerator {

    // 要生成的表名 (我们之前创建的)
    private static final List<String> TABLES_TO_GENERATE = Arrays.asList("pet_gallery");

    // 基础包名 (根据你的 pom.xml)
    private static final String BASE_PACKAGE = "com.tox.tox.pets";

    
    /**
     * 运行这个 main 方法来生成代码
     */
    public static void main(String[] args) {
        
        // 与应用共用数据库配置，支持环境变量和项目根目录的 .env。
        StandardEnvironment environment = new StandardEnvironment();
        ConfigDataEnvironmentPostProcessor.applyTo(environment);
        DataSourceConfig.Builder dscBuilder = new DataSourceConfig.Builder(
                environment.getRequiredProperty("spring.datasource.url"),
                environment.getRequiredProperty("spring.datasource.username"),
                environment.getRequiredProperty("spring.datasource.password")
        );
        
        // 2. 执行生成器
        FastAutoGenerator.create(dscBuilder)
                // 3. 全局配置
                .globalConfig(builder -> {
                    builder.author("tox") // 设置作者
                            .outputDir(System.getProperty("user.dir") + "/src/main/java") // 文件输出目录
                            .commentDate("yyyy-MM-dd"); // 日期格式
                })
                // 4. 包配置
                .packageConfig(builder -> {
                    builder.parent(BASE_PACKAGE) // 父包名
                            .entity("model")      // 实体类包
                            .mapper("mapper")     // Mapper 接口包
                            .service("service")   // Service 接口包
                            .serviceImpl("service.impl") // Service 实现包
                            .controller("controller");  // Controller 包
                })
                // 5. 策略配置 (最重要)
                .strategyConfig(builder -> {
                    builder.addInclude(TABLES_TO_GENERATE) // ❗ 设置需要生成的表名
                            
                            // --- Entity 策略 ---
                            .entityBuilder()
                            .enableLombok() // ❗ 开启 Lombok
                            .naming(NamingStrategy.underline_to_camel) // 表名转驼峰
                            .columnNaming(NamingStrategy.underline_to_camel) // 字段转驼峰
                            .enableFileOverride()
                            
                            // --- Mapper 策略 ---
                            .mapperBuilder()
                            .enableMapperAnnotation() // ❗ 在 Mapper 接口上添加 @Mapper 注解
                            .enableFileOverride()
                            
                            // --- Controller 策略 ---
                            .controllerBuilder()
                            .enableFileOverride()
                            .enableRestStyle(); // ❗ 开启 @RestController 风格
                })
                .execute(); // 执行

        System.out.println("✅ 代码生成完毕！");
        System.out.println("✅ 请刷新你的项目目录 (Refresh) 查看新文件。");
    }
}