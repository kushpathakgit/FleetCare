package com.fleetcare.unit;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiTextEmbeddingAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.retry.autoconfigure.SpringAiRetryAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies Spring AI 1.1.8 auto-configuration instantiates strictly ONE ChatModel bean
 * (Gemini OR Ollama) and strictly ONE EmbeddingModel bean (Google GenAI text embedding).
 */
class AiBeanSelectionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    RestClientAutoConfiguration.class,
                    SpringAiRetryAutoConfiguration.class,
                    ToolCallingAutoConfiguration.class,
                    GoogleGenAiChatAutoConfiguration.class,
                    GoogleGenAiEmbeddingConnectionAutoConfiguration.class,
                    GoogleGenAiTextEmbeddingAutoConfiguration.class,
                    OllamaApiAutoConfiguration.class,
                    OllamaChatAutoConfiguration.class,
                    OllamaEmbeddingAutoConfiguration.class
            ))
            .withPropertyValues(
                    "spring.ai.model.embedding=none",
                    "spring.ai.model.embedding.text=google-genai",
                    "spring.ai.google.genai.api-key=not-configured",
                    "spring.ai.google.genai.embedding.api-key=not-configured",
                    "spring.ai.ollama.base-url=http://host.docker.internal:11434",
                    "spring.ai.ollama.chat.options.model=gemma4:latest",
                    "spring.ai.ollama.chat.options.temperature=0.2",
                    "spring.ai.google.genai.chat.options.model=gemini-3.5-flash-lite",
                    "spring.ai.google.genai.chat.options.temperature=0.2",
                    "spring.ai.google.genai.embedding.text.options.model=gemini-embedding-001",
                    "spring.ai.google.genai.embedding.text.options.dimensions=1536"
            );

    @Test
    void selectsOnlyGoogleGenAiChatModelByDefault() {
        contextRunner
                .withPropertyValues("spring.ai.model.chat=google-genai")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ChatModel.class);
                    assertThat(ctx.getBean(ChatModel.class)).isInstanceOf(GoogleGenAiChatModel.class);
                    assertThat(ctx).hasSingleBean(EmbeddingModel.class);
                    assertThat(ctx.getBean(EmbeddingModel.class)).isInstanceOf(GoogleGenAiTextEmbeddingModel.class);
                });
    }

    @Test
    void selectsOnlyOllamaChatModelWhenSwitchedToOllama() {
        contextRunner
                .withPropertyValues("spring.ai.model.chat=ollama")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ChatModel.class);
                    assertThat(ctx.getBean(ChatModel.class)).isInstanceOf(OllamaChatModel.class);
                    assertThat(ctx).hasSingleBean(EmbeddingModel.class);
                    assertThat(ctx.getBean(EmbeddingModel.class)).isInstanceOf(GoogleGenAiTextEmbeddingModel.class);
                });
    }
}
