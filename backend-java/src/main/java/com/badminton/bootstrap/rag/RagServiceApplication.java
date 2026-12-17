package com.badminton.bootstrap.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * 知识库服务（rag-service）独立微服务启动类（端口 18094）。
 *
 * <p>放在 {@code com.badminton.bootstrap.rag} 独立根包中，既避免与主后端
 * {@code MesApplication} 在 {@code @WebMvcTest} 中触发双 {@code @SpringBootConfiguration} 冲突，
 * 又通过 {@code scanBasePackages} 精确只扫描 {@code common} 与 {@code module.rag}。
 */
@SpringBootApplication(scanBasePackages = {
        "com.badminton.mes.common",
        "com.badminton.mes.module.rag"
})
@EntityScan("com.badminton.mes.module.rag.dal.entity")
@EnableJpaRepositories("com.badminton.mes.module.rag.dal.repository")
public class RagServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagServiceApplication.class, args);
    }
}
