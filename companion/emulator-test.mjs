import { serve } from './meter.mjs'
import { randomBytes } from 'node:crypto'
import { once } from 'node:events'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'

const key = randomBytes(32)
const server = serve(key, async () => ({
  fetched: Date.now(),
  rows: [
    {model:'Gemini', label:'Weekly', left:81, reset:Date.now()+604800000},
    {model:'Gemini', label:'5h', left:28, reset:Date.now()+18000000}
  ]
}))
server.listen(38471, '127.0.0.1')
await once(server, 'listening')
try {
  const {stdout} = await promisify(execFile)(process.env.ANDROID_HOME + '/platform-tools/adb.exe',
    ['-s',process.argv[2],'shell','am','instrument','-w','-e','class',
      'com.kmnexus.codexmeter.providers.antigravity.CompanionTest','-e','fixtureKey',key.toString('base64url'),
      'dev.viper.codexmeter.debug.test/androidx.test.runner.AndroidJUnitRunner'], {timeout:60000})
  console.log(stdout)
  if (!stdout.includes('OK (1 test)')) process.exitCode = 1
} finally {
  server.close()
}
