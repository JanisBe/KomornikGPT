const {execFileSync} = require('node:child_process');
const assert = require('node:assert/strict');
const app = process.argv[2];
const origin = 'https://localhost';

function request(cookies, path, body, method = body ? 'POST' : 'GET', status = 200) {
    const args = ['exec', '-i', app, 'curl', '-ksS', '-b', cookies, '-c', cookies, '-X', method];
    if (method !== 'GET') {
        const token = execFileSync('docker', ['exec', app, 'awk', '$6=="XSRF-TOKEN" {print $7}', cookies],
            {encoding: 'utf8'}).trim();
        assert.ok(token, 'Missing XSRF cookie');
        args.push('-H', 'X-XSRF-TOKEN: ' + token);
        if (body instanceof URLSearchParams) {
            for (const [key, value] of body) args.push('--form-string', key + '=' + value);
        } else if (body) {
            args.push('--json', '@-');
        }
    }
    const response = execFileSync('docker', [...args, '-w', '\n%{http_code}', origin + path], {
        input: body instanceof URLSearchParams ? undefined : JSON.stringify(body), encoding: 'utf8', timeout: 15000
    });
    assert.equal(response.slice(-3), String(status), method + ' ' + path);
    return response.slice(0, -4);
}

module.exports = {request, origin};
