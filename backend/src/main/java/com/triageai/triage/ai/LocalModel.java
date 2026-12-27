package com.triageai.triage.ai;

import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import java.time.Duration;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.ai.ollama.management.OllamaModelManager;
import org.springframework.ai.ollama.management.PullModelStrategy;

/** Gets a model of the local Ollama server ready. */
class LocalModel {

  private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(30);

  private final OllamaModelManager manager;
  private final String name;

  LocalModel(OllamaApi ollama, String name) {
    this.manager =
        new OllamaModelManager(
            ollama,
            ModelManagementOptions.builder().timeout(DOWNLOAD_TIMEOUT).maxRetries(1).build());
    this.name = name;
  }

  /**
   * Downloads the model if it is missing.
   *
   * @throws ModelFailureException if Ollama does not answer or cannot get the model
   */
  void prepare() {
    if (isDownloaded()) {
      return;
    }
    try {
      manager.pullModel(name, PullModelStrategy.ALWAYS);
    } catch (RuntimeException e) {
      throw new ModelFailureException(Kind.DOWNLOAD_FAILED);
    }
  }

  private boolean isDownloaded() {
    try {
      return manager.isModelAvailable(name);
    } catch (RuntimeException e) {
      throw new ModelFailureException(Kind.UNAVAILABLE);
    }
  }
}
