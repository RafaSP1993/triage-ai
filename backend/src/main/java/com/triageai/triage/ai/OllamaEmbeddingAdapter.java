package com.triageai.triage.ai;

import com.triageai.triage.EmbeddingPort;
import com.triageai.triage.EmbeddingUnavailableException;
import java.time.Duration;
import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.ai.ollama.management.OllamaModelManager;
import org.springframework.ai.ollama.management.PullModelStrategy;
import org.springframework.stereotype.Component;

/**
 * Embeddings of the local Ollama server.
 *
 * <p>Sends the texts as they are: the model of this project only wants an instruction before a
 * question, and here both sides of a comparison are incidents.
 */
@Component
class OllamaEmbeddingAdapter implements EmbeddingPort {

  private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(30);

  private final EmbeddingModel embeddingModel;
  private final OllamaApi ollama;
  private final String model;

  OllamaEmbeddingAdapter(
      EmbeddingModel embeddingModel, OllamaApi ollama, EmbeddingProperties properties) {
    this.embeddingModel = embeddingModel;
    this.ollama = ollama;
    this.model = properties.model();
  }

  @Override
  public String model() {
    return model;
  }

  @Override
  public void prepareModel() {
    var options =
        ModelManagementOptions.builder()
            .pullModelStrategy(PullModelStrategy.WHEN_MISSING)
            .timeout(DOWNLOAD_TIMEOUT)
            .maxRetries(1)
            .build();
    try {
      new OllamaModelManager(ollama, options).pullModel(model, PullModelStrategy.WHEN_MISSING);
    } catch (RuntimeException e) {
      throw new EmbeddingUnavailableException(
          "Ollama does not answer or could not download the model " + model + ".", e);
    }
  }

  @Override
  public List<float[]> embed(List<String> texts) {
    try {
      return embeddingModel.embed(texts);
    } catch (RuntimeException e) {
      throw new EmbeddingUnavailableException(
          "The model " + model + " in Ollama does not answer.", e);
    }
  }
}
