import test from 'node:test';
import assert from 'node:assert/strict';
import { processVoiceTurn } from '../src/providers.js';

const ENV_KEYS = [
  'ASSEMBLYAI_API_KEY',
  'OPENROUTER_API_KEY',
  'OPENROUTER_MODEL',
  'ELEVENLABS_API_KEY',
  'ELEVENLABS_VOICE_ID',
];

test('runs the mocked AssemblyAI → OpenRouter → ElevenLabs voice pipeline', async () => {
  const originalFetch = globalThis.fetch;
  const previousEnv = Object.fromEntries(ENV_KEYS.map((key) => [key, process.env[key]]));
  const calls = [];
  const audio = Buffer.from([0x49, 0x44, 0x33, 0x04, 0x05, 0x06]);

  process.env.ASSEMBLYAI_API_KEY = 'test-assembly-key';
  process.env.OPENROUTER_API_KEY = 'test-openrouter-key';
  process.env.OPENROUTER_MODEL = 'test/model';
  process.env.ELEVENLABS_API_KEY = 'test-eleven-key';
  process.env.ELEVENLABS_VOICE_ID = 'test-voice';

  globalThis.fetch = async (input, init = {}) => {
    const url = String(input);
    const method = init.method || 'GET';
    calls.push({ url, method, headers: init.headers || {}, body: init.body });

    if (url === 'https://api.assemblyai.com/v2/upload') {
      return new Response(JSON.stringify({ upload_url: 'https://cdn.example.test/audio' }), { status: 200 });
    }
    if (url === 'https://api.assemblyai.com/v2/transcript' && method === 'POST') {
      return new Response(JSON.stringify({ id: 'transcript-test-id' }), { status: 200 });
    }
    if (url === 'https://api.assemblyai.com/v2/transcript/transcript-test-id' && method === 'GET') {
      return new Response(JSON.stringify({ status: 'completed', text: 'Explain Newton’s first law.' }), { status: 200 });
    }
    if (url === 'https://openrouter.ai/api/v1/chat/completions') {
      return new Response(JSON.stringify({ choices: [{ message: { content: 'An object stays at rest or in motion unless a force changes it.' } }] }), { status: 200 });
    }
    if (url.startsWith('https://api.elevenlabs.io/v1/text-to-speech/test-voice?')) {
      return new Response(audio, { status: 200, headers: { 'content-type': 'audio/mpeg' } });
    }
    if (url === 'https://api.assemblyai.com/v2/transcript/transcript-test-id' && method === 'DELETE') {
      return new Response(null, { status: 204 });
    }
    throw new Error(`Unexpected mocked provider request: ${method} ${url}`);
  };

  try {
    const result = await processVoiceTurn({
      wav: Buffer.from('mock wav data'),
      history: [{ role: 'user', content: 'What is motion?' }, { role: 'assistant', content: 'A change in position.' }],
    });

    assert.equal(result.transcript, 'Explain Newton’s first law.');
    assert.equal(result.reply, 'An object stays at rest or in motion unless a force changes it.');
    assert.equal(Buffer.from(result.audioBase64, 'base64').toString('hex'), audio.toString('hex'));

    const transcriptRequest = calls.find((call) => call.url === 'https://api.assemblyai.com/v2/transcript' && call.method === 'POST');
    assert.ok(transcriptRequest);
    const transcriptBody = JSON.parse(transcriptRequest.body);
    assert.deepEqual(transcriptBody.speech_models, ['universal-2']);
    assert.equal(transcriptBody.language_detection, true);

    const llmRequest = calls.find((call) => call.url === 'https://openrouter.ai/api/v1/chat/completions');
    assert.ok(llmRequest);
    const llmBody = JSON.parse(llmRequest.body);
    assert.equal(llmBody.model, 'test/model');
    assert.equal(llmBody.messages.at(-2).content, 'A change in position.');
    assert.equal(llmBody.messages.at(-1).content, 'Explain Newton’s first law.');

    const ttsRequest = calls.find((call) => call.url.startsWith('https://api.elevenlabs.io/v1/text-to-speech/test-voice?'));
    assert.ok(ttsRequest);
    assert.equal(JSON.parse(ttsRequest.body).text, result.reply);
    assert.ok(calls.some((call) => call.method === 'DELETE' && call.url.endsWith('/transcript-test-id')));
  } finally {
    globalThis.fetch = originalFetch;
    for (const key of ENV_KEYS) {
      if (previousEnv[key] === undefined) delete process.env[key];
      else process.env[key] = previousEnv[key];
    }
  }
});
