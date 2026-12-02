package io.github.guyk.fxcheck.domain;

/** Worst finding wins: any FAIL beats WARN, and no findings is PASS. */
public enum Status {
  PASS,
  WARN,
  FAIL
}
