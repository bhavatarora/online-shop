package com.shop;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Tests never send real emails: this keeps them, and can fail on purpose like a mail server that is down. */
public class RecordingMailSender extends JavaMailSenderImpl {

  private final List<SimpleMailMessage> sent = new CopyOnWriteArrayList<>();
  private volatile boolean failing;

  @Override
  public void send(SimpleMailMessage... messages) {
    if (failing) {
      throw new MailSendException("The test mail server is down");
    }
    sent.addAll(List.of(messages));
  }

  public List<SimpleMailMessage> sent() {
    return sent;
  }

  public void failing(boolean failing) {
    this.failing = failing;
  }

  public void reset() {
    sent.clear();
    failing = false;
  }
}
