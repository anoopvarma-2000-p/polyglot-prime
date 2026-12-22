# BridgeLink Channels: MLLP and TCP Test Clients

This folder contains two BridgeLink channels that QA uses to send test messages to the **nexus-ingestion-api** TCP listener (`NettyTcpServer`) through the AWS Network Load Balancer. They are test clients only. They do not receive traffic, and they are not part of the 1115 ingestion flow.

| Channel file | Channel name | Sends | NLB port | Expected reply |
|--------------|--------------|-------|----------|----------------|
| `MLLP-Client-via ALB-2575.xml` | MLLP-Client-via ALB-2575 | HL7v2 wrapped in MLLP | `2575` | HL7 ACK (`MSH` / `MSA` / `NTE`) |
| `TCP-Client-via ALB-2574.xml` | TCP-Client-via ALB-2574 | Any text wrapped in STX / ETX+LF | `2574` | `ACK\|<interactionId>\|<version>\|<timestamp>` |

Both channels send to the same host:

```
nlbNes-1F843-YrP4LBZkgFtZ-f0fc3bb95a1029e9.elb.us-east-1.amazonaws.com
```

---

## ⚙️ How the Ingestion API Chooses MLLP or TCP

The ingestion API decides how to handle a message from the **port configuration** of the port the message arrived on, not from the message itself:

| Port `responseType` | Handling | Framing the port expects |
|---------------------|----------|--------------------------|
| `mllp` | HL7 processing, HL7 ACK | MLLP: `0x0B` … `0x1C 0x0D` |
| `outbound` | HL7 processing, HL7 ACK, **ZNT segment required** | MLLP: `0x0B` … `0x1C 0x0D` |
| `tcp` (or anything else) | Generic processing, plain-text ACK | TCP: `0x02` … `0x03 0x0A` |

If the framing does not match the port's `responseType`, the API rejects the message with a NACK and stores the payload for diagnostics (see [Troubleshooting](#-troubleshooting)).

**Before testing, confirm in the deployed port configuration** (`PORT_CONFIG_S3_BUCKET` / `PORT_CONFIG_S3_KEY`) that:

- port `2575` has `responseType` `mllp` or `outbound`, and
- port `2574` has `responseType` `tcp`.

The example configuration in [TCP.md](../../../nexus-ingestion-api/TCP.md) shows `2574` as an `mllp` port. If the deployed configuration matches that example, change the TCP channel's port to one configured as `tcp`.

---

## 📦 Channel Overview

Both channels use the same layout:

| Setting | Value |
|---------|-------|
| Source connector | Channel Reader (messages are sent by hand from the dashboard) |
| Destination connector | TCP Sender, client mode, one connection per message |
| Data types | RAW in and out |
| Message storage | Development (all content is kept, so QA can inspect each message) |
| Queueing / retries | Off: a failed send shows as ERROR straight away |

### MLLP-Client-via ALB-2575

| Setting | Value |
|---------|-------|
| Transmission mode | MLLP v1: start `0B`, end `1C0D` |
| Remote port | `2575` |
| Response timeout | 5 seconds |
| Template | `${hl7Input}` |

The source transformer prepares the HL7 message:

1. Replaces a literal `\r` (backslash + r, as typed in a text box) with a real carriage return.
2. Replaces every line feed with a carriage return, so a message pasted with normal line breaks becomes valid HL7 segment separators.
3. Puts the result in `globalMap` as `hl7Input`, which the destination template sends.

The channel does **not** check the HL7 ACK. A message shows as SENT whenever a reply arrives, so QA must open the **Response** tab and check the acknowledgment code in `MSA-1` (`AA` = accepted, `AE` / `AR` = error / rejected).

### TCP-Client-via ALB-2574

| Setting | Value |
|---------|-------|
| Transmission mode | Basic, with no start or end bytes |
| Remote port | `2574` |
| Response timeout | 10 seconds |
| Charset | UTF-8 |
| Template | `${tcpInput}` |

The source transformer adds the ingestion API's TCP delimiters itself (the `NettyTcpServer` defaults):

| Byte | Name | Position | Ingestion API setting |
|------|------|----------|-----------------------|
| `0x02` | STX | Start of message | `TCP_MESSAGE_START_DELIMITER` |
| `0x03` | ETX | End of message, byte 1 | `TCP_MESSAGE_END_DELIMITER_1` |
| `0x0A` | LF | End of message, byte 2 | `TCP_MESSAGE_END_DELIMITER_2` |

- The payload is sent **as-is** apart from the delimiters. Line endings are not changed.
- If the payload already starts with STX or ends with ETX+LF, those bytes are removed first so the message is not wrapped twice.
- If the payload contains ETX+LF in the middle, a warning is logged: the ingestion API ends the message at the first ETX+LF, so anything after it is lost.
- The framed message is kept in `channelMap` as `tcpInput`.

The ingestion API's reply does not start with STX, so the channel does not use BridgeLink's framing to read it. It reads until the ingestion API closes the connection, which happens about 50 ms after the reply on a port with no `keepAliveTimeout`.

A response transformer then checks the reply and sets the message status:

| Reply starts with | Status | Status message |
|-------------------|--------|----------------|
| `ACK\|` | SENT | `Ingestion API ACK received` |
| `NACK\|` | ERROR | `Ingestion API returned NACK` (full reply in the error) |
| anything else | ERROR | `Unexpected response from ingestion API` (full reply in the error) |

The reply, with surrounding whitespace removed, is also stored in `channelMap` as `tcpResponse`.

---

## 🚀 Sending a Test Message

1. In the BridgeLink Administrator, **Channels → Import Channel**, and select the XML file.
2. Save and **Deploy** the channel. Both channels start automatically after deploy.
3. On the **Dashboard**, right-click the channel and choose **Send Message**.
4. Paste the payload and click **Process Message**.
5. Right-click the channel → **View Messages**, select the message, and open the destination's **Response** tab to see the reply from the ingestion API.

### Sample payload: MLLP channel (port 2575)

An HL7v2 ORU^R01 message with a ZNT segment, which an `outbound` port requires. Paste it with normal line breaks; the channel converts them to carriage returns.

```
MSH|^~\&||GHC|||||ORU^R01|||2.5|
PID||5003637762^^^HEALTHELINK:FACID^MRN|5003637762^^^HEALTHELINK:FACID^MRN ||Cheng^Agnes^Brenda||19700908|F|Cheng^Agnes^^|9|3695 First Court^^Larchmont^KY^23302^USA^^^DOUGLAS||282-839-3300^P^PH||ENG|SINGLE|12|5433165929|185-10-7482|||||||||||N
PV1||O|||||C1^Smith^Sid^^^^^^GHC|||||||EO|||||GHC_V1|||||||||||||||||||||||||20111022094500|20111022094500|
ORC||GHC-P1|GHC-F1||||^^^201110100910||201110100912|||C1^Smith^Sid^^^^^^GHC|GHC||||||||GHC||||||||LAB|
OBR||GHC-P1|GHC-F1|RGL^Random Glucose^L|||201110101214|||||||201110100937||C1^Smith^Sid^^^^^^GHC||||||201110101227|||F|
OBX||NM|GLU^GLUCOSE||12.3|mmol/l|70-99||||F|||201110101214|
ZNT||ORU|R01|PUSH_ppl|||||5003637762^healthelink:EGSMC~64654645^healthelink:CHG|68cc652a10ae317aef21b255|userId^Test^User^fgff:uytu|
```

Expected reply: an HL7 ACK with `MSA|AA|…` and an `NTE` segment carrying `InteractionID: <uuid> | TechBDIngestionApiVersion: <version>`.

### Sample payload: TCP channel (port 2574)

The ingestion API does not parse generic TCP payloads, so any text works (XML, JSON, plain text, or the HL7 message above). For example:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<test>
  <source>QA</source>
  <message>TCP ingestion test</message>
</test>
```

Expected reply:

```
ACK|3f9c2a1e-7b4d-4c1a-9e2f-8a6b5c4d3e2f|<ingestion API version>|2026-12-22T10:15:30.123Z
```

The first field after `ACK` is the **interaction ID**. Use it to find the message in the ingestion API logs, in S3 (payload and metadata) and in the SQS queue configured for the port.

---

## 🛠 Troubleshooting

| What QA sees | Cause | Fix |
|--------------|-------|-----|
| TCP channel: `MSH…` reply with `MSA\|AR` and "expecting HL7 message with MLLP wrappers. Received message delimited with TCP delimiters instead." Status is ERROR (*Unexpected response*). | The TCP channel sent to a port configured as `mllp` / `outbound`. | Point the TCP channel at a port configured as `tcp`, or use the MLLP channel. |
| MLLP channel: `NACK\|…\|MLLP_WRAPPER_FOUND_EXPECTED_TCP\|…` reply. | The MLLP channel sent to a port configured as `tcp`. | Point the MLLP channel at an `mllp` / `outbound` port, or use the TCP channel. |
| MLLP channel: `MSA\|AR` or `MSA\|AE` mentioning a missing ZNT segment. | The port is `outbound` and the message has no ZNT segment. | Add a ZNT segment, as in the sample above. |
| TCP channel: `NACK\|InteractionId^…\|ErrorTraceId^…\|ERROR\|<reason>\|…` | The ingestion API failed to process the message. | Search the ingestion API logs for the `ErrorTraceId`. |
| Connection refused, or a timeout with no reply. | The port is not open on the NLB, no ingestion API task is listening, or a security group blocks the BridgeLink server. | Check the NLB listener and target group health for that port. |
| TCP channel: each message takes about 10 seconds. | The port has a `keepAliveTimeout`, so the ingestion API keeps the connection open after replying and the channel waits for its response timeout. | Expected for keep-alive ports. Use a port without `keepAliveTimeout` for faster tests. |
| TCP channel: message stored but cut short. | The payload contains ETX+LF (`0x03 0x0A`) in the middle; the channel logs a warning when it does. | Remove that byte sequence from the payload. |

---

## ⚠️ Notes

- **Shared `globalMap` in the MLLP channel.** The MLLP channel passes the message through `globalMap`, which every channel on the BridgeLink server shares. Two people sending through it at the same moment could send each other's message. The TCP channel uses `channelMap`, which is per message, and does not have this problem.
- **Endpoint is hard-coded.** The NLB host name and ports are written into each channel. To test another environment, edit **Remote Address** and **Remote Port** on the destination.
- **No TLS.** Both channels send in plain text. Do not use them with real patient data.

---

## 🔗 Related Documentation

- [Ingestion API TCP / MLLP listener (TCP.md)](../../../nexus-ingestion-api/TCP.md)
- [BridgeLink Channels index](../README.md)
