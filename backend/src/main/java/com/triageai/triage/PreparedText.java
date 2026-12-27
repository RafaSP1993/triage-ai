package com.triageai.triage;

import com.triageai.incident.IncidentText;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * What the embedding model reads of an incident.
 *
 * @param hash tells whether a vector belongs to this text
 */
record PreparedText(UUID incidentId, String text, String hash) {

  /** The start of a description explains the problem. The rest is mostly logs. */
  private static final int MAX_DESCRIPTION = 2_000;

  static PreparedText from(IncidentText incident) {
    String text = join(incident.title(), incident.startOfDescription(MAX_DESCRIPTION));
    return new PreparedText(incident.id(), text, sha256(text));
  }

  static String join(String title, String description) {
    return title + "\n" + description;
  }

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "PreparedText[incidentId=" + incidentId + "]";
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
