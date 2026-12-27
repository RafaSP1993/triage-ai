/**
 * Everything that helps to resolve an incident by its meaning: its classification, the search of
 * similar ones, and the commands that import the incidents of Kafka and evaluate the models.
 *
 * <p>Knows the models only through its own interfaces. The incidents never depend on this package.
 */
package com.triageai.triage;
