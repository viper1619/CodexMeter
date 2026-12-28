import { createServer } from 'node:net'
import { createCipheriv, createHmac, randomBytes, timingSafeEqual } from 'node:crypto'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { networkInterfaces } from 'node:os'
import { existsSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

export function parseUsage(output) {
  const rows = []
  for (const line of JSON.parse(output).response.split(/\r?\n/)) {
    const [group, period, value, time] = line.split('\t').map(s => s.trim())
    if (!/^Gemini/i.test(group) || !/^\d{1,3}%$/.test(value)) continue
    const left = parseInt(value, 10)
    const label = /weekly/i.test(period) ? 'Weekly' : /five hour|5.hour/i.test(period) ? '5h' : null
    const model = /flash/i.test(group) ? 'Flash' : /pro/i.test(group) ? 'Pro' : 'Gemini'
    const reset = time ? Date.parse(time) : 0
    if (label && left <= 100 && Number.isFinite(reset)) rows.push({model, label, left, reset})
  }
  if (!rows.length) throw Error('No Gemini quota windows')
  return rows
}

const local = fileURLToPath(new URL('../build/tools/agy.exe', import.meta.url))
const cli = existsSync(local) ? local : 'agy.exe'
let cached
let pending
async function usage() {
  if (cached && Date.now() - cached.fetched < 60000) return cached
  pending ??= promisify(execFile)(cli, ['usage', '--json'], {windowsHide:true, timeout:30000})
    .then(({stdout}) => {
      cached = {rows:parseUsage(stdout), fetched:Date.now()}
      return cached
    }).finally(() => { pending = undefined })
  return pending
}

// Each connection gets a fresh challenge. Only an authenticated client can trigger a CLI call.
export function serve(key, read = usage) {
  return createServer(socket => {
    socket.on('error', () => socket.destroy())
    socket.setTimeout(45000, () => socket.destroy())
    const challenge = randomBytes(32)
    socket.write(challenge)
    const expected = createHmac('sha256', key).update(challenge).digest()
    let proof = Buffer.alloc(0)
    socket.on('data', async chunk => {
      proof = Buffer.concat([proof, chunk])
      if (proof.length < 32) return
      if (proof.length !== 32 || !timingSafeEqual(proof, expected)) return socket.destroy()
      socket.pause()
      try {
        const payload = await read()
        const iv = randomBytes(12)
        const cipher = createCipheriv('aes-256-gcm', key, iv)
        cipher.setAAD(challenge)
        socket.end(Buffer.concat([iv, cipher.update(JSON.stringify(payload)), cipher.final(), cipher.getAuthTag()]))
      } catch {
        console.error('Quota unavailable. Check agy usage --json.')
        socket.destroy()
      }
    })
  })
}

if (import.meta.main) {
  const addresses = Object.values(networkInterfaces()).flat().filter(n =>
    n.family === 'IPv4' && !n.internal && /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(n.address))
  const host = process.argv[2] ?? addresses[0]?.address
  if (!addresses.some(n => n.address === host)) throw Error('Select a private LAN IPv4 address')
  const {loadKey} = await import('./pair.mjs')
  const key = loadKey()
  await usage().catch(() => { throw Error('Run agy and sign in, then verify agy usage --json') })
  serve(key).listen(38471, host, () => {
    console.log('Keep this window open. Paste this private pairing code into Antigravity on your phone:')
    console.log(host + ':' + key.toString('base64url'))
  })
}
