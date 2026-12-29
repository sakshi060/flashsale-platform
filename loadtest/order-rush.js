// Flash-sale rush: every virtual user is a different buyer firing ONE order at the same moment.
// Run: SALE_ID=<id> USERS=300 k6 run loadtest/order-rush.js
import http from 'k6/http';
import { Counter } from 'k6/metrics';

const APP = __ENV.APP || 'http://localhost:8080';          // signup/login go straight to the app
const GATEWAY = __ENV.GATEWAY || 'http://localhost:8000';  // the rush goes through the gateway, like real clients
const SALE_ID = Number(__ENV.SALE_ID);
const USERS = Number(__ENV.USERS || 300);
const RUN = Date.now();                                    // unique emails and keys per run
const JSON_HEADERS = { headers: { 'Content-Type': 'application/json' } };

const placed = new Counter('orders_placed');
const soldOut = new Counter('orders_sold_out');
const other = new Counter('orders_other');

export const options = {
    setupTimeout: '5m',                                      // creating hundreds of users takes a while (bcrypt)
    scenarios: {
        rush: { executor: 'per-vu-iterations', vus: USERS, iterations: 1, maxDuration: '2m' },
    },
};

// Runs once before the rush: one test account and one token per virtual user, 20 at a time
export function setup() {
    const tokens = [];
    for (let start = 0; start < USERS; start += 20) {
        const emails = [];
        for (let i = start; i < Math.min(start + 20, USERS); i++) {
            emails.push(`load-${RUN}-${i}@test.local`);
        }
        http.batch(emails.map((email) => ['POST', `${APP}/api/v1/auth/signup`,
            JSON.stringify({ email, password: 'loadtest-pass', name: 'Load Test' }), JSON_HEADERS]));
        const logins = http.batch(emails.map((email) => ['POST', `${APP}/api/v1/auth/login`,
            JSON.stringify({ email, password: 'loadtest-pass' }), JSON_HEADERS]));
        logins.forEach((response) => tokens.push(response.json('data.accessToken') || response.json('accessToken')));
    }
    return { tokens };
}

// The rush itself: all virtual users start together, each places exactly one order
export default function (data) {
    const response = http.post(`${GATEWAY}/api/v1/orders`,
        JSON.stringify({ flashSaleId: SALE_ID, quantity: 1 }),
        { headers: {
                'Content-Type': 'application/json',
                Authorization: `Bearer ${data.tokens[__VU - 1]}`,
                'Idempotency-Key': `${RUN}-${__VU}`,
            } });
    if (response.status === 201) placed.add(1);
    else if (response.status === 409) soldOut.add(1);
    else {
        other.add(1);
        console.warn(`status=${response.status} body=${String(response.body).substring(0, 100)}`);
    }
}