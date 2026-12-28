package com.triageai.triage.ai;

import com.triageai.triage.EmbeddingPort;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

/**
 * Embeddings of the local Ollama server.
 *
 * <p>Sends the texts as they are: the model of this project only wants an instruction before a
 * question, and here both sides of a comparison are incidents.
 */
@Component
class OllamaEmbeddingAdapter implements EmbeddingPort {

  private final EmbeddingModel embeddingModel;
  private final LocalModel localModel;
  private final String model;

  OllamaEmbeddingAdapter(
      EmbeddingModel embeddingModel,
      OllamaConnectionDetails connection,
      EmbeddingProperties properties) {
    this.embeddingModel = embeddingModel;
    this.model = properties.model();
    this.localModel = new LocalModel(RestCalls.ollama(connection, properties.timeout()), model);
  }

  @Override
  public String model() {
    return model;
  }

  @Override
  public void prepareModel() {
    localModel.prepare();
  }

  @Override
  public List<float[]> embed(List<String> texts) {
    try {
      return embeddingModel.embed(texts);
    } catch (ResourceAccessException | TransientAiException e) {
      throw new ModelFailureException(Kind.UNAVAILABLE);
    } catch (RuntimeException e) {
      throw new ModelFailureException(Kind.REJECTED);
    }
  }
}
