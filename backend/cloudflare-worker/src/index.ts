export interface Env { GEMINI_API_KEY: string; GEMINI_MODEL?: string; }
type RequestBody = { question?: string; rawText?: string; options?: Array<{label:string;text:string}> };
export default {
 async fetch(request: Request, env: Env): Promise<Response> {
  const headers = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Methods":"POST, OPTIONS","Access-Control-Allow-Headers":"Content-Type, Authorization","Content-Type":"application/json; charset=utf-8"};
  if(request.method==="OPTIONS") return new Response(null,{headers});
  if(request.method!=="POST") return Response.json({error:"Method not allowed"},{status:405,headers});
  if(!env.GEMINI_API_KEY) return Response.json({error:"Backend is not configured"},{status:503,headers});
  try {
   const body=await request.json() as RequestBody;
   if(!body.question?.trim()&&!body.rawText?.trim()) return Response.json({error:"Question text is required"},{status:400,headers});
   const prompt=["You are a careful multiple-choice quiz assistant. Return only JSON with optionLabel, answerText, explanation, confidence. If evidence is insufficient, set confidence below 0.35.","Question: "+(body.question||body.rawText||""),"Options: "+JSON.stringify(body.options||[])].join("\n");
   const model=env.GEMINI_MODEL||"gemini-2.5-flash";
   const upstream=await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${env.GEMINI_API_KEY}`,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({contents:[{parts:[{text:prompt}]}],generationConfig:{responseMimeType:"application/json",temperature:0.1}})});
   const data=await upstream.json() as any;
   if(!upstream.ok) return Response.json({error:"AI provider request failed"},{status:502,headers});
   const raw=data?.candidates?.[0]?.content?.parts?.[0]?.text;
   if(typeof raw!=="string") return Response.json({error:"AI provider returned no answer"},{status:502,headers});
   const answer=JSON.parse(raw);
   if(typeof answer.optionLabel!=="string"||typeof answer.confidence!=="number") return Response.json({error:"AI response schema invalid"},{status:502,headers});
   return Response.json({optionLabel:answer.optionLabel,answerText:String(answer.answerText||""),explanation:String(answer.explanation||""),confidence:Math.max(0,Math.min(1,answer.confidence))},{headers});
  } catch { return Response.json({error:"Invalid request or response"},{status:400,headers}); }
 }
};
