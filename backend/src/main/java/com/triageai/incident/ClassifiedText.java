package com.triageai.incident;

/** The text of an imported incident and the classification that it has in Jira. */
public record ClassifiedText(IncidentText text, IncidentClassification values) {}
