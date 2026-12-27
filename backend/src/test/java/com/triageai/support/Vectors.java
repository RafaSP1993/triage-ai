package com.triageai.support;

/** Vectors with a known similarity to {@link #TARGET}, that no other text has by accident. */
public final class Vectors {

  /** The size that the database expects. */
  public static final int SIZE = 1024;

  /** The directions from here on are only for these vectors. */
  static final int RESERVED = 1000;

  public static final float[] TARGET = similar(1);

  private Vectors() {}

  /** Returns a vector whose cosine similarity to {@link #TARGET} is the given one. */
  public static float[] similar(double similarity) {
    float[] vector = new float[SIZE];
    vector[RESERVED] = (float) similarity;
    vector[RESERVED + 1] = (float) Math.sqrt(1 - similarity * similarity);
    return vector;
  }
}
