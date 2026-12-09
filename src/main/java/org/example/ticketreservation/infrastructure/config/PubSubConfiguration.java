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

    var builder = Publisher.newBuilder(topicName);

    if (properties.credentialsJson() != null
        && !properties.credentialsJson().isBlank()) {

      builder.setCredentialsProvider(
          FixedCredentialsProvider.create(
              resolveCredentials(properties)
          )
      );
    }

    return builder.build();
  }

  private GoogleCredentials resolveCredentials(
      PubSubProperties properties
  ) throws IOException {

    try (var inputStream = new ByteArrayInputStream(
        properties.credentialsJson()
            .getBytes(StandardCharsets.UTF_8)
    )) {
      return ServiceAccountCredentials
          .fromStream(inputStream)
          .createScoped(
              "https://www.googleapis.com/auth/pubsub"
          );
    }
  }
}
