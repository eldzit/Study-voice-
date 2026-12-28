const DEFAULT_TIMEOUT_MS = 25_000;

function requireEnv(name) {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Server configuration is missing ${name}.`);
  return value;
}

async function fetchTimed(url, init, timeoutMs = DEFAULT_TIMEOUT_MS) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch(url, { ...init, signal: controller.signal });
    if (!response.ok) {
      const detail = (await response.text().catch(() => '')).slice(0, 500);
      throw new Error(`Provider request failed (${response.status}): ${detail || response.statusText}`);
    }
    return response;
  } catch (error) {
    if (controller.signal.aborted) throw new Error('A voice provider timed out. Please try again.');
    throw error;
  } finally {
    clearTimeout(timer);
  }
}

function safeText(value, max = 1800) {
  return String(value ?? '').replace(/\u0000/g, '').trim().slice(0, max);
}

async function transcribeWithAssemblyAI(wav) {
  const key = requireEnv('ASSEMBLYAI_API_KEY');
  const upload = await fetchTimed('https://api.assemblyai.com/v2/upload', {
    method: 'POST',
    headers: { authorization: key, 'content-type': 'application/octet-stream' },
    body: wav,
  }, 30_000);
  const uploadJson = await upload.json();
  if (typeof uploadJson.upload_url !== 'string') throw new Error('Speech provider did not return an upload URL.');

  const created = await fetchTimed('https://api.assemblyai.com/v2/transcript', {
    method: 'POST',
    headers: { authorization: key, 'content-type': 'application/json' },
    body: JSON.stringify({
      audio_url: uploadJson.upload_url,
      speech_models: ['universal-2'],
      language_detection: true,
      punctuate: true,
      format_text: true,
    }),
  }, 15_000);
  const job = await created.json();
  if (typeof job.id !== 'string') throw new Error('Speech provider did not create a transcription job.');

  let finalText = '';
  const deadline = Date.now() + 45_000;
  try {
    while (Date.now() < deadline) {
      const statusRes = await fetchTimed(`https://api.assemblyai.com/v2/transcript/${job.id}`, {
        headers: { authorization: key },
      }, 8_000);
      const state = await statusRes.json();
      if (state.status === 'completed') {
        finalText = safeText(state.text, 4000);
        break;
      }
      if (state.status === 'error') throw new Error(`Speech recognition failed: ${safeText(state.error, 240)}`);
      await new Promise(resolve => setTimeout(resolve, 850));
    }
  } finally {
    // Transcript deletion is best-effort and must not replace the user's actual result.
    void fetch(`https://api.assemblyai.com/v2/transcript/${job.id}`, {
      method: 'DELETE', headers: { authorization: key }, signal: AbortSignal.timeout(5000),
    }).catch(() => {});
  }
  if (!finalText) throw new Error('Speech recognition took too long. Please try again.');
  return finalText;
}

async function generateStudentReply(messages) {
  const key = requireEnv('OPENROUTER_API_KEY');
  const model = requireEnv('OPENROUTER_MODEL');
  const response = await fetchTimed('https://openrouter.ai/api/v1/chat/completions', {
    method: 'POST',
    headers: {
      authorization: `Bearer ${key}`,
      'content-type': 'application/json',
      'HTTP-Referer': process.env.OPENROUTER_SITE_URL || 'https://example.com',
      'X-Title': process.env.OPENROUTER_APP_NAME || 'StudyVoice',
    },
    body: JSON.stringify({
      model,
      messages,
      max_tokens: 420,
      temperature: 0.35,
      stream: false,
    }),
  }, 25_000);
  const result = await response.json();
  const reply = safeText(result.choices?.[0]?.message?.content, 1800);
  if (!reply) throw new Error('The AI provider returned an empty answer.');
  return reply;
}

async function synthesizeWithElevenLabs(text) {
  const key = requireEnv('ELEVENLABS_API_KEY');
  const voiceId = requireEnv('ELEVENLABS_VOICE_ID');
  const model = process.env.ELEVENLABS_MODEL_ID?.trim() || 'eleven_multilingual_v2';
  const url = `https://api.elevenlabs.io/v1/text-to-speech/${encodeURIComponent(voiceId)}?output_format=mp3_44100_128`;
  const response = await fetchTimed(url, {
    method: 'POST',
    headers: {
      'xi-api-key': key,
      'content-type': 'application/json',
      accept: 'audio/mpeg',
    },
    body: JSON.stringify({
      text,
      model_id: model,
      voice_settings: { stability: 0.45, similarity_boost: 0.75 },
    }),
  }, 20_000);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (!bytes.length || bytes.length > 3 * 1024 * 1024) throw new Error('Speech audio was empty or too large.');
  return bytes;
}

export async function processVoiceTurn({ wav, history }) {
  const transcript = await transcribeWithAssemblyAI(wav);
  const system = {
    role: 'system',
    content: [
      'You are StudyVoice, a voice-first study companion for secondary-school students.',
      'Help students understand school subjects, revise concepts, explore ideas and ask follow-up questions.',
      'Use clear, age-appropriate language. Match the language the student speaks, including Bengali or English.',
      'Speak naturally: no markdown, bullet lists, emojis, tables, headings, or stage directions.',
      'Usually answer in 1–4 short sentences, but be accurate and useful. Ask at most one follow-up question.',
      'Encourage learning and reasoning rather than pretending to be a human teacher.',
      'Do not request a student’s address, phone number, passwords, school login, or other identifying details.',
      'Do not provide instructions for dangerous activities, illegal substances, weapons, self-harm, or sexual content involving minors.',
    ].join(' '),
  };
  const messages = [system, ...history.slice(-16), { role: 'user', content: transcript }];
  const reply = await generateStudentReply(messages);
  const audio = await synthesizeWithElevenLabs(reply);
  return { transcript, reply, audioBase64: audio.toString('base64') };
}
