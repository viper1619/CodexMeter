import test from 'node:test'
import assert from 'node:assert/strict'
import { connect } from 'node:net'
import { once } from 'node:events'
import { randomBytes, createHmac, createDecipheriv } from 'node:crypto'
import { serve, parseUsage } from './meter.mjs'

const response = 'Gemini Models\tWeekly Limit Remaining\t97%\t2027-01-02T23:29:25Z\nGemini Models\tFive Hour Limit Remaining\t0%\t\nClaude and GPT models\tWeekly Limit Remaining\t100%\t'
const rows = parseUsage(JSON.stringify({response}))
test('only publishes Gemini percentages and UTC resets', () => {
  assert.equal(rows.length, 2)
  assert.equal(rows[0].reset, Date.parse('2027-01-02T23:29:25Z'))
  assert.equal(rows[1].left, 0)
  assert.equal(rows[1].reset, 0)
  assert.throws(() => parseUsage('{"response":"unknown"}'))
})

test('checks pairing before reading quotas and authenticates response', async t => {
  const key = randomBytes(32)
  let calls = 0
  const server = serve(key, async () => { calls++; return {rows} })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  t.after(() => server.close())
  for (const valid of [false, true]) {
    const socket = connect(server.address().port, '127.0.0.1')
    const [challenge] = await once(socket,'data')
    socket.write(createHmac('sha256', valid ? key : randomBytes(32)).update(challenge).digest())
    const chunks = []
    for await (const chunk of socket) chunks.push(chunk)
    const reply = Buffer.concat(chunks)
    if (!valid) {
      assert.equal(calls, 0)
      assert.equal(reply.length, 0)
      continue
    }
    const cipher = createDecipheriv('aes-256-gcm', key, reply.subarray(0,12))
    cipher.setAAD(challenge)
    cipher.setAuthTag(reply.subarray(-16))
    const payload = Buffer.concat([cipher.update(reply.subarray(12,-16)), cipher.final()])
    assert.deepEqual(JSON.parse(payload), {rows})
    assert.equal(calls, 1)
  }
})
