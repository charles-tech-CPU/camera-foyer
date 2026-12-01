package com.charles.camerafoyer.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Lance une commande externe et renvoie sa sortie (stdout et stderr melanges). La sortie est lue
 * dans un thread a part pour que le processus ne se bloque jamais sur un tampon plein, et le
 * processus est tue s'il depasse le delai.
 */
@Component
public class CommandRunner {

    public String run(Duration timeout, List<String> command) {
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException ex) {
            throw new MediaException("Impossible de lancer " + command.get(0), ex);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = Thread.ofVirtual().start(() -> copy(process.getInputStream(), output));
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new MediaException(command.get(0) + " : delai depasse (" + timeout + ")");
            }
            reader.join();
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new MediaException(command.get(0) + " interrompu", ex);
        }
        String text = output.toString(StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
            throw new MediaException(command.get(0) + " a echoue (code " + process.exitValue() + ") : " + text.strip());
        }
        return text;
    }

    private static void copy(InputStream in, ByteArrayOutputStream out) {
        try (in) {
            in.transferTo(out);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
