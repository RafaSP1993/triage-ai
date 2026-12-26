package com.triageai.triage;

import com.triageai.incident.ImportedIncidentService;
import com.triageai.incident.IncidentText;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Prepares the text of incidents for similarity search. */
@Service
public class EmbeddingService {

  private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

  private static final int GROUP = 8;
  private static final int GROUPS_BETWEEN_LOGS = 25;

  /** The start of a description explains the problem. The rest is mostly logs. */
  private static final int MAX_DESCRIPTION = 2_000;

  private final ImportedIncidentService incidents;
  private final EmbeddingRepository embeddings;
  private final EmbeddingPort model;
  private final Clock clock;

  EmbeddingService(
      ImportedIncidentService incidents,
      EmbeddingRepository embeddings,
      EmbeddingPort model,
      Clock clock) {
    this.incidents = incidents;
    this.embeddings = embeddings;
    this.model = model;
    this.clock = clock;
  }

  /**
   * Prepares the imported incidents that are new, whose text changed or that another model
   * prepared. Saves them in small groups, so after a failure the next call continues where this one
   * stopped.
   *
   * @return how many were prepared
   * @throws EmbeddingUnavailableException if the model cannot be used
   */
  public int prepareImported() {
    Map<UUID, String> prepared = embeddings.hashes(model.model());
    List<PendingText> pending =
        incidents.importedTexts().stream()
            .map(PendingText::from)
            .filter(text -> !text.hash().equals(prepared.get(text.incidentId())))
            .toList();
    if (pending.isEmpty()) {
      return 0;
    }
    log.info("Getting the model {} ready. The first time, it is downloaded.", model.model());
    model.prepareModel();
    log.info("Preparing {} incidents for similarity search.", pending.size());
    for (int start = 0; start < pending.size(); start += GROUP) {
      int end = Math.min(start + GROUP, pending.size());
      prepare(pending.subList(start, end));
      if (end % (GROUP * GROUPS_BETWEEN_LOGS) == 0) {
        log.info("{} of {} prepared.", end, pending.size());
      }
    }
    return pending.size();
  }

  private void prepare(List<PendingText> group) {
    List<float[]> vectors = model.embed(group.stream().map(PendingText::text).toList());
    for (int i = 0; i < group.size(); i++) {
      PendingText text = group.get(i);
      embeddings.save(
          text.incidentId(), model.model(), text.hash(), vectors.get(i), clock.instant());
    }
  }

  private record PendingText(UUID incidentId, String text, String hash) {

    static PendingText from(IncidentText incident) {
      String description = incident.description();
      String start =
          description.length() <= MAX_DESCRIPTION
              ? description
              : description.substring(0, MAX_DESCRIPTION);
      String text = incident.title() + "\n" + start;
      return new PendingText(incident.id(), text, sha256(text));
    }

    private static String sha256(String text) {
      try {
        byte[] hash =
            MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
      } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
