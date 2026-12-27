package com.triageai.triage.ai;

import com.triageai.shared.config.InvalidConfigurationException;
import com.triageai.triage.KafkaImportCommand;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Stops the application if the provider is unknown or has no key. Runs before Spring AI creates the
 * model: without a key, it either stops with a long technical error or fails much later.
 */
@Component
@Profile("!" + KafkaImportCommand.PROFILE)
class ChatProviderCheck implements BeanFactoryPostProcessor, EnvironmentAware {

  private Environment environment;

  @Override
  public void setEnvironment(Environment environment) {
    this.environment = environment;
  }

  @Override
  public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
    switch (environment.getProperty("triage.chat.provider", "")) {
      case ChatProperties.OLLAMA -> {}
      case ChatProperties.ANTHROPIC ->
          requireKey("anthropic", "spring.ai.anthropic.api-key", "ANTHROPIC_API_KEY");
      case ChatProperties.OPENAI ->
          requireKey("openai", "spring.ai.openai.api-key", "OPENAI_API_KEY");
      case ChatProperties.DEEPSEEK ->
          requireKey("deepseek", "triage.chat.deepseek.api-key", "DEEPSEEK_API_KEY");
      case ChatProperties.MISTRAL ->
          requireKey("mistral", "triage.chat.mistral.api-key", "MISTRAL_API_KEY");
      default ->
          throw new InvalidConfigurationException(
              "CHAT_PROVIDER must be ollama, anthropic, openai, deepseek or mistral.");
    }
  }

  private void requireKey(String provider, String property, String variable) {
    if (!StringUtils.hasText(environment.getProperty(property))) {
      throw new InvalidConfigurationException(
          "CHAT_PROVIDER is " + provider + " but " + variable + " is not set.");
    }
  }
}
