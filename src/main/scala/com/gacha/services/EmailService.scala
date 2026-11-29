package com.gacha.services

import com.azure.communication.email.{EmailClient, EmailClientBuilder}
import com.azure.communication.email.models.{EmailAddress, EmailMessage}
import scala.concurrent.{ExecutionContext, Future, blocking}
import com.typesafe.config.ConfigFactory
import scala.jdk.CollectionConverters._

class EmailService(implicit ec: ExecutionContext) {
  
  private val config = ConfigFactory.load()
  
  // Read Azure Communication Services config from Environment Variables
  private val connectionString = sys.env.getOrElse("AZURE_COMMUNICATION_CONNECTION_STRING", "")
  private val senderAddress = sys.env.getOrElse("EMAIL_SENDER_ADDRESS", "")
  
  private val emailClient: Option[EmailClient] = if (connectionString.nonEmpty) {
    try {
      Some(new EmailClientBuilder().connectionString(connectionString).buildClient())
    } catch {
      case e: Exception => 
        println(s"Failed to initialize EmailClient: ${e.getMessage}")
        None
    }
  } else None

  def sendVerificationCode(to: String, code: String): Future[Unit] = Future {
    emailClient match {
      case Some(client) if senderAddress.nonEmpty =>
        try {
          val subject = "Gacha Simulator Verification Code"
          val bodyHtml = s"<html><body><h1>Verification Code</h1><p>Your code is: <strong>$code</strong></p></body></html>"
          val bodyPlain = s"Your verification code is: $code"
          
          val emailMessage = new EmailMessage()
            .setSenderAddress(senderAddress)
            .setToRecipients(List(new EmailAddress(to)).asJava)
            .setSubject(subject)
            .setBodyPlainText(bodyPlain)
            .setBodyHtml(bodyHtml)

          blocking {
            val poller = client.beginSend(emailMessage)
            val result = poller.getFinalResult()
            println(s"Email sent to $to with MessageId: ${result.getId}")
          }
        } catch {
          case e: Exception =>
            println(s"Failed to send email to $to via Azure: ${e.getMessage}")
            e.printStackTrace()
            // Fallback
            println(s"!!! VERIFICATION CODE FOR $to: $code !!!")
        }
      case _ =>
        // Simulation mode
        println(s"!!! [SIMULATION] VERIFICATION CODE FOR $to: $code !!!")
    }
  }
}
