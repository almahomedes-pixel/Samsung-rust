import http from 'node:http';

const PORT = Number(process.env.PORT || 8787);
const API_KEY = process.env.OPENAI_API_KEY;
const MODEL = process.env.OPENAI_MODEL || 'gpt-6.3-astra';

if (!API_KEY) {
  console.error('Falta configurar OPENAI_API_KEY en el entorno del servidor.');
  process.exit(1);
}

const server = http.createServer(async (req, res) => {
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  if (req.method !== 'POST' || req.url !== '/api/chat') {
    res.writeHead(404); return res.end(JSON.stringify({ error: 'Ruta no encontrada' }));
  }
  try {
    let raw = '';
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 20000) throw new Error('Solicitud demasiado grande');
    }
    const body = JSON.parse(raw || '{}');
    const message = typeof body.message === 'string' ? body.message.trim() : '';
    if (!message || message.length > 8000) {
      res.writeHead(400); return res.end(JSON.stringify({ error: 'Mensaje vacío o demasiado largo' }));
    }
    const upstream = await fetch('https://api.openai.com/v1/responses', {
      method: 'POST',
      headers: { 'Authorization': `Bearer ${API_KEY}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ model: MODEL, input: message })
    });
    const data = await upstream.json();
    if (!upstream.ok) {
      console.error('OpenAI API error:', upstream.status, data?.error?.type || 'unknown');
      res.writeHead(upstream.status >= 500 ? 502 : upstream.status);
      return res.end(JSON.stringify({ error: 'El proveedor de IA rechazó la solicitud. Revisa la configuración del servidor.' }));
    }
    let reply = typeof data.output_text === 'string' ? data.output_text : '';
    if (!reply && Array.isArray(data.output)) {
      reply = data.output.flatMap(item => item.content || [])
        .filter(part => part.type === 'output_text')
        .map(part => part.text || '').join('\n');
    }
    res.writeHead(200);
    res.end(JSON.stringify({ reply }));
  } catch (error) {
    console.error('Request error:', error.message);
    res.writeHead(400); res.end(JSON.stringify({ error: 'No se pudo procesar la solicitud' }));
  }
});

server.listen(PORT, '0.0.0.0', () => console.log(`DeXRust AI proxy listening on ${PORT}`));
