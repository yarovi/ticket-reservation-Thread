package org.example.ticketreservation.infrastructure.config;

import com.google.api.gax.core.FixedCredentialsProvider;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.auth.oauth2.UserCredentials;
import com.google.cloud.pubsub.v1.Publisher;
import com.google.pubsub.v1.TopicName;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
public class PubSubConfiguration {

  @Bean(destroyMethod = "shutdown")
  public Publisher checkInPublisher(
      PubSubProperties properties
  ) throws IOException {

    TopicName topicName = TopicName.of(
        properties.projectId(),
        properties.topicId()
    );

    return Publisher.newBuilder(topicName)
        .setCredentialsProvider(
            FixedCredentialsProvider.create(
                resolveCredentials(properties)
            )
        )
        .build();
  }

  private GoogleCredentials resolveCredentials(
      PubSubProperties properties
  ) throws IOException {

    String credentialsJson = properties.credentialsJson();

    if (credentialsJson == null || credentialsJson.isBlank()) {
      return GoogleCredentials.getApplicationDefault();
    }

    try (var inputStream = new ByteArrayInputStream(
        credentialsJson.getBytes(StandardCharsets.UTF_8)
    )) {
      return UserCredentials.fromStream(inputStream);
    }
  }
}
