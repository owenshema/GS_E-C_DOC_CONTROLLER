/**
 * Sends the portal's emails from your own Gmail, for hosts that block normal email or when no email service is set up.
 *
 * 1. Paste this into a new project at https://script.google.com and save it.
 * 2. Choose "setup" at the top, click Run, and allow it to send email as you.
 * 3. Click Deploy > New deployment > Web app. Execute as: Me. Who has access: Anyone.
 * 4. Give the portal the address as MAIL_SCRIPT_URL and restart it. Its log then shows PORTAL_PUBLIC_KEY.
 * 5. Paste that below, save, and use Deploy > Manage deployments > Edit > New version > Deploy.
 *
 * Only emails signed by the portal are sent. The public key is not a secret: it can check signatures, not make them.
 * The portal keeps its own key in its database, so repeat step 5 if it moves to a new, empty database.
 * To stop it, use Deploy > Manage deployments > Archive.
 */
const PORTAL_PUBLIC_KEY = '';

const MAX_AGE_MS = 10 * 60 * 1000;

function setup() {
  console.log('Emails left today: ' + MailApp.getRemainingDailyQuota());
}

function doPost(event) {
  let result;
  try {
    const content = event.postData.contents;
    result = isSigned(content, event.parameter.signature) ? send(JSON.parse(content)) : 'NOT_SIGNED';
  } catch (error) {
    console.error(error);
    result = 'FAILED';
  }
  return ContentService.createTextOutput(JSON.stringify({ result: result })).setMimeType(ContentService.MimeType.JSON);
}

/** Checks an RSA signature (PKCS #1 v1.5, SHA-256), which Apps Script has no function for. */
function isSigned(content, signature) {
  if (!/^[0-9a-f]{512}$/.test(PORTAL_PUBLIC_KEY) || !/^[0-9a-f]{512}$/.test(signature)) return false;
  const modulus = BigInt('0x' + PORTAL_PUBLIC_KEY);
  const value = BigInt('0x' + signature);
  if (value >= modulus) return false;

  // value ^ 65537 mod modulus
  let power = value;
  for (let i = 0; i < 16; i++) power = (power * power) % modulus;
  const opened = ((power * value) % modulus).toString(16);

  const digest = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, content, Utilities.Charset.UTF_8)
    .map((byte) => (byte & 255).toString(16).padStart(2, '0'))
    .join('');
  return opened === '1' + 'ff'.repeat(202) + '003031300d060960864801650304020105000420' + digest;
}

function send(email) {
  // An old request cannot be used again.
  if (!(Math.abs(Date.now() - email.sentAt) < MAX_AGE_MS)) return 'NOT_SIGNED';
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
