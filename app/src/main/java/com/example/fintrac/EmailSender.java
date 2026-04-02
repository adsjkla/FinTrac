package com.example.fintrac;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

public class EmailSender {

    // ILAGAY MO DITO YUNG GMAIL MO AT YUNG 16-LETTER APP PASSWORD
    private static final String SENDER_EMAIL = "fintracauth@gmail.com";
    private static final String APP_PASSWORD = "ebsnosocoegdmzhn";

    public static void sendOTPEmail(String recipientEmail, String otpCode, EmailCallback callback) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            try {
                Properties props = new Properties();
                props.put("mail.smtp.auth", "true");
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.host", "smtp.gmail.com");
                props.put("mail.smtp.port", "587");

                Session session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(SENDER_EMAIL, APP_PASSWORD);
                    }
                });

                Message message = new MimeMessage(session);
                message.setFrom(new InternetAddress(SENDER_EMAIL));
                message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipientEmail));
                message.setSubject("FinTrac - Your OTP Verification Code");

                // Yung mismong laman ng email
                String emailBody = "Hello,\n\n" +
                        "Your One-Time Password (OTP) for FinTrac is: " + otpCode + "\n\n" +
                        "Please enter this code in the app to verify your account. " +
                        "If you did not request this, please ignore this email.\n\n" +
                        "Thanks,\nFinTrac Team";

                message.setText(emailBody);

                Transport.send(message); // Ito yung mismong nagse-send

                // Kapag success
                if (callback != null) {
                    callback.onSuccess();
                }

            } catch (MessagingException e) {
                e.printStackTrace();
                // Kapag nag-fail
                if (callback != null) {
                    callback.onFailure(e.getMessage());
                }
            }
        });
    }

    // Interface para malaman ng kabilang class kung success o hindi ang pag-send
    public interface EmailCallback {
        void onSuccess();
        void onFailure(String error);
    }
}