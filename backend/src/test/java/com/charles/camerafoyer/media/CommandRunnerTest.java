package com.charles.camerafoyer.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Lance le "java" qui execute les tests : une commande disponible partout (Windows, CI Linux). */
class CommandRunnerTest {

    private static final String JAVA = ProcessHandle.current().info().command().orElseThrow();

    private final CommandRunner runner = new CommandRunner();

    @Test
    void renvoieLaSortieDeLaCommande() {
        assertThat(runner.run(Duration.ofMinutes(1), List.of(JAVA, "-version"))).contains("version");
    }

    @Test
    void codeDeRetourNonNulEstUneErreur() {
        assertThatThrownBy(() -> runner.run(Duration.ofMinutes(1), List.of(JAVA, "--option-inconnue")))
                .isInstanceOf(MediaException.class)
                .hasMessageContaining("a echoue");
    }

    @Test
    void commandeIntrouvableEstUneErreur(@TempDir Path dir) {
        String absent = dir.resolve("absent").toString();
        assertThatThrownBy(() -> runner.run(Duration.ofMinutes(1), List.of(absent)))
                .isInstanceOf(MediaException.class)
                .hasMessageContaining("Impossible de lancer");
    }

    @Test
    void delaiDepasseTueLeProcessus(@TempDir Path dir) throws IOException {
        Path source = Files.writeString(
                dir.resolve("Attente.java"),
                "class Attente { public static void main(String[] a) throws Exception { Thread.sleep(60000); } }");
        List<String> command = List.of(JAVA, source.toString());
        assertThatThrownBy(() -> runner.run(Duration.ofSeconds(1), command))
                .isInstanceOf(MediaException.class)
                .hasMessageContaining("delai depasse");
    }
}
