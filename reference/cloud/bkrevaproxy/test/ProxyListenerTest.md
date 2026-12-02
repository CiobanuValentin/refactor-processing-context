# ProxyListenerTest (cloud, bkrevaproxy), pozele din 02.12

Clasa (334 de linii) este aceeași cu `reference/cloud/rvdrproxy/test/ProxyListenerTest.java`: aceleași constante, aceiași helperi (`givenContextAfterIntegrityCheck`, `addingError`, `consume`, `consumeWithFixedEventTime`, `signalMap`, `PublishCalls`, `capturePublish`, `statusSetFor`, `invokedMethods`). Diferențe:

- `PROXY_NAME = "EVA"`.
- În `consume_whenErrorsButNoSignal_...` eroarea este `new Error("400", "Bad Request")`.
- Nume diferite: `consume_whenCorrelationIsMissing_shouldPublishOnlyErrorsAndStop`, `consume_whenBusinessKeyOrFlowIdMissing_shouldPublishStatusKoAndErrorsWithoutCallingEva`.
- Un test în plus:

```java
@Test
void consume_whenStatusMessageMissing_shouldPublishStatusOnSignalWithBusinessKeyAndFlowId() {
    givenContextAfterIntegrityCheck(null, List.of(), new HashMap<>());

    consumeWithFixedEventTime(CORRELATION);

    PublishCalls published = capturePublish(verify(kafkaPublisher));
    Signal statusSignal = published.signal.getValue();

    assertThat(published.topic.getValue()).isEqualTo(STATUS_TOPIC);
    assertThat(statusSignal.getBusinessKey()).hasToString(BUSINESS_KEY);
    assertThat(statusSignal.getFlowId()).hasToString(FLOW_ID);
    assertThat(statusSignal.getProperties()).containsOnly(entry(STATUS, OK));
}
```

Lista testelor: `whenNoErrors_shouldSetStatusOkAndPublishOnlyStatus`, `whenErrorsExist_shouldSetStatusKoAndPublishStatusThenErrors`, `whenOnlyErrorSignalsExist_...`, `whenErrorsButNoSignal_shouldBuildSignalWithBusinessKeyAndFlowIdAndPublishIt`, `whenStatusMessageMissing_...`, `whenStatusUpdateFails_shouldStillPublishStatusAndErrors`, `whenCorrelationIsMissing_...`, `whenBusinessKeyOrFlowIdMissing_...`, `whenIntegrityCheckThrows_shouldWrapInProcessingFailedExceptionAndPublishNothing`, `whenApplicationEmptyCheckThrows_shouldStopBeforeIntegrityCheck`.

În fluxul nou, semnalul de status cu businessKey și flowId e construit de `ProxyResultPublisher` (testat în common).
