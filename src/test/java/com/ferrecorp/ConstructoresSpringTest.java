package com.ferrecorp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Si una clase de Spring tiene varios constructores (por ejemplo, uno extra para las pruebas), uno debe llevar
 * {@code @Autowired}; si no, el sistema no arranca («No default constructor found»). Las demás pruebas no lo
 * detectan porque no levantan el sistema completo. Pasó con ProteccionLogin (C29) y DashboardService (C30).
 */
class ConstructoresSpringTest {

    @Test
    void lasClasesConVariosConstructoresIndicanCualUsar() throws Exception {
        var escaner = new ClassPathScanningCandidateComponentProvider(false);
        escaner.addIncludeFilter(new AnnotationTypeFilter(Component.class)); // incluye @Service, @Repository, @RestController…
        List<String> sinIndicar = new ArrayList<>();
        for (BeanDefinition bd : escaner.findCandidateComponents("com.ferrecorp")) {
            Class<?> clase = Class.forName(bd.getBeanClassName());
            Constructor<?>[] constructores = clase.getDeclaredConstructors();
            boolean hayVacio = Arrays.stream(constructores).anyMatch(c -> c.getParameterCount() == 0);
            boolean marcado = Arrays.stream(constructores).anyMatch(c -> c.isAnnotationPresent(Autowired.class));
            if (constructores.length > 1 && !hayVacio && !marcado) {
                sinIndicar.add(clase.getSimpleName());
            }
        }
        assertThat(sinIndicar).as("Clases con varios constructores y ninguno con @Autowired").isEmpty();
    }
}
