package com.yaswanth.nag;

/**
 * What the LLM found in a sentence. Nothing here is trusted until Java has checked it.
 * The day is kept as it was spoken ("friday", "10th"), because small models are bad at dates.
 * The time is 24-hour HH:MM. Day and time are empty when they weren't said.
 */
public record Reading(String task, Type type, Boundary boundary, String day, String time) {

    public enum Type { CALL, MESSAGE, EVENT, TASK }

    public enum Boundary { BEFORE, BY, AT, NONE }
}
