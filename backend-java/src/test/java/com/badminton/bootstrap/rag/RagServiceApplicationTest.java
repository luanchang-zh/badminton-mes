package com.badminton.bootstrap.rag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

class RagServiceApplicationTest {

    @Test
    @DisplayName("RagServiceApplication 仅扫描 common 与 module.rag，且与 MesApplication 根包隔离")
    void scanScopeIsIsolatedToCommonAndRag() {
        SpringBootApplication app = RagServiceApplication.class.getAnnotation(SpringBootApplication.class);
        assertThat(app).isNotNull();
        assertThat(app.scanBasePackages()).containsExactlyInAnyOrder(
                "com.badminton.mes.common",
                "com.badminton.mes.module.rag");

        EntityScan entityScan = RagServiceApplication.class.getAnnotation(EntityScan.class);
        assertThat(entityScan).isNotNull();
        assertThat(entityScan.value()).containsExactly("com.badminton.mes.module.rag.dal.entity");

        EnableJpaRepositories jpaRepos =
                RagServiceApplication.class.getAnnotation(EnableJpaRepositories.class);
        assertThat(jpaRepos).isNotNull();
        assertThat(jpaRepos.value()).containsExactly("com.badminton.mes.module.rag.dal.repository");
    }
}
