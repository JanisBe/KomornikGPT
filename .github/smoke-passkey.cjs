const assert = require('node:assert/strict');
const {chromium} = require('playwright-core');
const {request, origin} = require('./smoke-http.cjs');

// Keep the app and its cookies in the isolated Docker network. Chrome only
// performs the WebAuthn ceremonies against a local, intercepted document.
async function testPasskey() {
    const browser = await chromium.launch({channel: 'chrome'});
    try {
        const page = await browser.newPage();
        await page.route('**/*', route => route.fulfill({contentType: 'text/html', body: '<body></body>'}));
        await page.goto(origin);
        const session = await page.context().newCDPSession(page);
        await session.send('WebAuthn.enable');
        await session.send('WebAuthn.addVirtualAuthenticator', {
            options: {
                protocol: 'ctap2', transport: 'internal', hasResidentKey: true,
                hasUserVerification: true, isUserVerified: true, automaticPresenceSimulation: true
            }
        });

        const signedIn = '/tmp/cookies';
        const creation = JSON.parse(request(signedIn, '/webauthn/register/options', {}));
        const credential = await page.evaluate(async options => {
            const publicKey = PublicKeyCredential.parseCreationOptionsFromJSON(options);
            return (await navigator.credentials.create({publicKey})).toJSON();
        }, creation);
        const registration = request(signedIn, '/webauthn/register', {publicKey: {credential, label: 'Smoke'}});
        assert.equal(JSON.parse(registration).success, true);

        // Never reuse the JWT or session that registered the credential.
        const fresh = '/tmp/passkey-cookies';
        request(fresh, '/index.html');
        const challenge = JSON.parse(request(fresh, '/webauthn/authenticate/options', {}));
        const assertion = await page.evaluate(async options => {
            const publicKey = PublicKeyCredential.parseRequestOptionsFromJSON(options);
            return (await navigator.credentials.get({publicKey})).toJSON();
        }, challenge);
        const user = JSON.parse(request(fresh, '/login/webauthn', assertion));
        assert.equal(user.authenticated, true);
        assert.equal(user.email, 'smoke@example.invalid');
        assert.ok(Array.isArray(JSON.parse(request(fresh, '/api/v1/dashboard')).totals));
        console.log('Passkey registration, fresh login and dashboard OK');
    } finally {
        await browser.close();
    }
}

testPasskey().catch(error => {
    console.error(error.message);
    process.exitCode = 1;
});
