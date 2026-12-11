package io.gatling.browser.recorder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

// Stands for gatling-browser's recorder: writes the arguments it's given, one per line, and fails when asked to
public final class BrowserRecorder {
  public static void main(String[] args) throws IOException {
    Files.write(Paths.get(System.getProperty("user.dir"), "target", "browser-recorder-args.txt"), Arrays.asList(args), StandardCharsets.UTF_8);
    if (Arrays.asList(args).contains("Fail")) {
      System.exit(3);
    }
  }
}
