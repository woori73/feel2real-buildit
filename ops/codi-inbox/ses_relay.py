"""Proposed SES receipt rule Lambda handler. Deployment requires owner approval."""
import hashlib
import hmac
import os
import re
import time
import urllib.error
import urllib.request

import boto3


def accepted_recipient(ses, domain):
    receipt = ses['receipt']
    for check in ('spamVerdict', 'virusVerdict'):
        if receipt.get(check, {}).get('status') != 'PASS':
            return None
    recipients = receipt.get('recipients', [])
    if len(recipients) != 1:
        return None
    address = recipients[0].lower()
    pattern = r'inbox-[0-9a-f]{48}@' + re.escape(domain)
    return address if re.fullmatch(pattern, address) else None


def handler(event, context):
    for record in event['Records']:
        ses = record['ses']
        recipient = accepted_recipient(ses, os.environ['MAIL_DOMAIN'])
        if not recipient:
            continue
        msg = ses['mail']['messageId']
        if not re.fullmatch(r'[A-Za-z0-9_-]{1,120}', msg):
            continue
        obj = boto3.client('s3').get_object(Bucket=os.environ['MAIL_BUCKET'], Key='raw/' + msg)
        with obj['Body'] as stream:
            if obj['ContentLength'] > 32 * 1024 * 1024:
                continue
            body = stream.read()
        sha = hashlib.sha256(body).hexdigest()
        timestamp = str(int(time.time()))
        payload = '\n'.join(('inbox-mail-v1', timestamp, recipient, msg, sha)).encode()
        key = boto3.client('secretsmanager').get_secret_value(SecretId=os.environ['RELAY_SECRET'])['SecretString']
        signature = hmac.new(key.encode(), payload, hashlib.sha256).hexdigest()
        req = urllib.request.Request(os.environ['RELAY_URL'], data=body, headers={
            'Content-Type': 'message/rfc822', 'X-Inbox-Time': timestamp, 'X-Inbox-Recipient': recipient,
            'X-Inbox-Message': msg, 'X-Inbox-SHA256': sha, 'X-Inbox-Signature': signature})
        try:
            with urllib.request.urlopen(req, timeout=45) as response:
                if response.status != 204:
                    raise RuntimeError('unexpected inbox relay status')
        except urllib.error.HTTPError as error:
            if error.code not in (400, 403, 413, 429):
                raise

