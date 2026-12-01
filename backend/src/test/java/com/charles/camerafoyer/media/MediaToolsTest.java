package com.charles.camerafoyer.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MediaToolsTest {

    private static final String JAVA = ProcessHandle.current().info().command().orElseThrow();

    private final CommandRunner runner = mock(CommandRunner.class);

    private MediaTools tools(String nice) {
        return new MediaTools(runner, "ffmpeg", "ffprobe", nice);
    }

    @SuppressWarnings("unchecked")
    private List<String> lastCommand() {
        ArgumentCaptor<List<String>> captor = ArgumentCaptor.forClass(List.class);
        verify(runner).run(any(Duration.class), captor.capture());
        return captor.getValue();
    }

    @Test
    void litLaDureeRenvoyeeParFfprobe() {
        when(runner.run(any(), any())).thenReturn("1234.5678\n");

        assertThat(tools("").durationSeconds(Path.of("v.mp4"))).isEqualTo(1234.5678);
        assertThat(lastCommand()).first().isEqualTo("ffprobe");
        assertThat(lastCommand()).last().isEqualTo("v.mp4");
    }

    @Test
    void dureeIllisibleEstUneErreur() {
        when(runner.run(any(), any())).thenReturn("N/A\n");

        assertThatThrownBy(() -> tools("").durationSeconds(Path.of("v.mp4"))).isInstanceOf(MediaException.class);
    }

    @Test
    void extraitUneImageAuMomentDemandeEtLaReduit() {
        tools("").extractFrame(Path.of("v.mp4"), 61.5, Path.of("v.jpg"));

        assertThat(lastCommand())
                .startsWith("ffmpeg")
                .containsSequence("-ss", "61.500", "-i", "v.mp4")
                .containsSequence("-vf", "scale=320:-2")
                .endsWith("v.jpg");
    }

    @Test
    void passeParNiceQuandIlExiste() {
        tools(JAVA).extractFrame(Path.of("v.mp4"), 0, Path.of("v.jpg"));

        assertThat(lastCommand()).startsWith(JAVA, "-n", "19", "ffmpeg");
    }

    @Test
    void ignoreNiceQuandIlEstAbsent() {
        tools("/chemin/absent/nice").extractFrame(Path.of("v.mp4"), -3, Path.of("v.jpg"));

        assertThat(lastCommand()).startsWith("ffmpeg").containsSequence("-ss", "0.000");
    }

    @Test
    void litLeCodecDeLaPremierePisteVideo() {
        when(runner.run(any(), any())).thenReturn("hevc\n");

        assertThat(tools("").videoCodec(Path.of("v.mov"))).isEqualTo("hevc");
        assertThat(lastCommand()).containsSequence("-select_streams", "v:0");
    }

    @Test
    void reencodeEnH264SurUnSeulCoeur() {
        tools("").convertToMp4(Path.of("v.mov"), Path.of("v.part"), true);

        assertThat(lastCommand())
                .containsSequence("-c:v", "libx264")
                .containsSequence("-pix_fmt", "yuv420p")
                .containsSequence("-threads", "1")
                .containsSequence("-movflags", "+faststart", "-f", "mp4", "v.part");
    }

    @Test
    void recopieSansReencoderUneVideoDejaEnH264() {
        tools("").convertToMp4(Path.of("v.mov"), Path.of("v.part"), false);

        assertThat(lastCommand()).containsSequence("-c", "copy").doesNotContain("libx264");
    }
}
