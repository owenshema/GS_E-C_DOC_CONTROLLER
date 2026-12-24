/**
 * Sends the portal's emails from your own Gmail, for hosts that block normal email or when no email service is set up.
 *
 * 1. Paste this into a new project at https://script.google.com and save it.
 * 2. Choose "setup" at the top, click Run, and allow it to send email as you. The log shows MAIL_SCRIPT_KEY.
 * 3. Click Deploy > New deployment > Web app. Execute as: Me. Who has access: Anyone. The address is MAIL_SCRIPT_URL.
 *
 * Anyone with both the address and the key can send email as you, so keep them private.
 * To stop it, use Deploy > Manage deployments > Archive.
 */
function setup() {
  const properties = PropertiesService.getScriptProperties();
  if (!properties.getProperty('KEY')) {
    properties.setProperty('KEY', (Utilities.getUuid() + Utilities.getUuid()).replace(/-/g, ''));
  }
  console.log('Emails left today: ' + MailApp.getRemainingDailyQuota());
  console.log('MAIL_SCRIPT_KEY: ' + properties.getProperty('KEY'));
}

function doPost(event) {
  let result;
  try {
    result = send(JSON.parse(event.postData.contents));
  } catch (error) {
    console.error(error);
    result = 'FAILED';
  }
  return ContentService.createTextOutput(JSON.stringify({ result: result })).setMimeType(ContentService.MimeType.JSON);
}

function send(email) {
  const key = PropertiesService.getScriptProperties().getProperty('KEY');
  if (!key || email.key !== key) return 'WRONG_KEY';
  if (MailApp.getRemainingDailyQuota() < email.recipients.length) return 'DAILY_LIMIT';

  const message = { subject: email.subject, body: email.text, name: email.fromName };
  message[email.blindCopy ? 'bcc' : 'to'] = email.recipients.join(',');
  if (email.html) message.htmlBody = email.html;
  if (email.replyTo) message.replyTo = email.replyTo;
  if (email.attachment) {
    message.attachments = [
      Utilities.newBlob(Utilities.base64Decode(email.attachment), 'application/octet-stream', email.attachmentName)
        .setContentTypeFromExtension(),
    ];
  }
  MailApp.sendEmail(message);
  return 'SENT';
}
