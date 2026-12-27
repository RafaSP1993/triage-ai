/**
 * Everything that helps to resolve an incident by its meaning. For now, the preparation of texts
 * for similarity search, their classification, and the commands that import the incidents of Kafka
 * and evaluate the model.
 *
 * <p>Knows the models only through its own interfaces. The incidents never depend on this package.
 */
package com.triageai.triage;
