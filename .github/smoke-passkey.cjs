const {execFileSync} = require('node:child_process');
const assert = require('node:assert/strict');
const {chromium} = require('playwright-core');

// Keep the app and its cookies in the isolated Docker network. Chrome only
// performs the WebAuthn ceremonies against a local, intercepted document.
const app = process.argv[2];
const origin = 'https://localhost';

function request(cookies, path, body) {
    const args = ['exec', '-i', app, 'curl', '-ksS', '-b', cookies, '-c', cookies];
    if (body) {
        const token = execFileSync('docker', ['exec', app, 'awk', '$6=="XSRF-TOKEN" {print $7}', cookies],
            {encoding: 'utf8'}).trim();
        assert.ok(token, 'Missing XSRF cookie');
        args.push('-H', 'X-XSRF-TOKEN: ' + token, '--json', '@-');
    }
    const response = execFileSync('docker', [...args, '-w', '\n%{http_code}', origin + path], {
        input: body && JSON.stringify(body), encoding: 'utf8', timeout: 15000
    });
    assert.equal(response.slice(-3), '200', path);
    return response.slice(0, -4);
}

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
