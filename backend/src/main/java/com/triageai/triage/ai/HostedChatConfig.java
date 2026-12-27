package com.triageai.triage.ai;

import com.triageai.triage.ai.ChatProperties.Connection;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.mistralai.MistralAiChatModel;
import org.springframework.ai.mistralai.MistralAiChatOptions;
import org.springframework.ai.mistralai.api.MistralAiApi;
import org.springframework.ai.mistralai.api.MistralAiApi.ChatCompletionRequest.ReasoningEffort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The chat models of DeepSeek and Mistral. The starters of Spring AI would create them without a
 * time limit, so only their modules are used. Those of Claude and OpenAI have one.
 */
@Configuration(proxyBeanMethods = false)
class HostedChatConfig {

  @Bean
  @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = ChatProperties.DEEPSEEK)
  DeepSeekChatModel deepSeekChatModel(ChatProperties properties) {
    Connection connection = properties.deepseek();
    return DeepSeekChatModel.builder()
        .deepSeekApi(
            DeepSeekApi.builder()
                .baseUrl(connection.baseUrl())
                .apiKey(connection.apiKey())
                .restClientBuilder(RestCalls.withTimeout(connection.timeout()))
                .build())
        .options(
            DeepSeekChatOptions.builder()
                .model(properties.model())
                .temperature(0.0)
                .disableThinking()
                .build())
        .retryTemplate(RestCalls.onlyOnce())
        .build();
  }

  @Bean
  @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = ChatProperties.MISTRAL)
  MistralAiChatModel mistralAiChatModel(ChatProperties properties) {
    Connection connection = properties.mistral();
    return MistralAiChatModel.builder()
        .mistralAiApi(
            MistralAiApi.builder()
                .baseUrl(connection.baseUrl())
                .apiKey(connection.apiKey())
                .restClientBuilder(RestCalls.withTimeout(connection.timeout()))
                .build())
        .options(
            MistralAiChatOptions.builder()
                .model(properties.model())
                .temperature(0.0)
                .reasoningEffort(ReasoningEffort.NONE)
                .build())
        .retryTemplate(RestCalls.onlyOnce())
        .build();
  }
}
