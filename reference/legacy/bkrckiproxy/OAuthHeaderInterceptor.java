// REFERINTA - cod existent (legacy, proxyobs master, bkrckiproxy), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
// Folderul config/: OAuthHeaderInterceptor, SoapClientConfig (nevazut).
package com.bnp.pf.transformation.ckiproxy.config;

@Slf4j
public class OAuthHeaderInterceptor extends AbstractPhaseInterceptor<Message> {

    private final ClientCredentialsGrant clientCredentialsGrant;
    private final WebClient webClient;
    private ClientAccessToken clientAccessToken;

    public OAuthHeaderInterceptor(String oauthServiceUrl, String clientId, String clientSecret, String scope) {
        super(Phase.POST_PROTOCOL);
        clientCredentialsGrant = new ClientCredentialsGrant(scope);
        clientCredentialsGrant.setClientId(clientId);
        clientCredentialsGrant.setClientSecret(clientSecret);
        webClient = WebClient.create(oauthServiceUrl, Collections.singletonList(new OAuthJSONProvider()));
    }

    @Override
    public void handleMessage(Message message) throws Fault {
        Map<String, List<String>> headers = (Map<String, List<String>>) message.get(Message.PROTOCOL_HEADERS);
        try {
            getOrRefreshAccessToken();
            log.info("Adding the Authorization header {} with token {}", clientAccessToken.getTokenType(), clientAccessToken.getTokenKey());
            headers.put("Authorization", Collections.singletonList("Bearer " + clientAccessToken.getTokenKey()));
        } catch (Exception ce) {
            log.error("Authorization header creation failed");
        }
    }

    private void getOrRefreshAccessToken() {
        if (clientAccessToken == null || (clientAccessToken.getExpiresIn() + clientAccessToken.getIssuedAt() < Instant.now().getEpochSecond())) {
            clientAccessToken = OAuthClientUtils.getAccessToken(webClient, clientCredentialsGrant);
        }
    }
}
