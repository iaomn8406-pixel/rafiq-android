package com.rafiq.app;

import java.util.ArrayList;
import java.util.List;

/** مزودو الموديلات: الرابط بيتحدد لوحده، والمستخدم مش بيكتبه. */
public class Providers {

    public static class P {
        public final String id;
        public final String name;
        public final String baseUrl;
        public final String[] fallback;
        public final boolean custom;

        P(String id, String name, String baseUrl, boolean custom, String... fallback) {
            this.id = id;
            this.name = name;
            this.baseUrl = baseUrl;
            this.custom = custom;
            this.fallback = fallback;
        }
    }

    public static final P[] ALL = new P[]{
            new P("openai", "OpenAI", "https://api.openai.com/v1", false,
                    "gpt-4.1-mini", "gpt-4.1", "gpt-4o", "gpt-4o-mini", "o4-mini"),
            new P("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", false,
                    "gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
            new P("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", false,
                    "openai/gpt-4.1-mini", "anthropic/claude-3.5-sonnet", "google/gemini-2.5-flash",
                    "meta-llama/llama-3.3-70b-instruct"),
            new P("groq", "Groq", "https://api.groq.com/openai/v1", false,
                    "llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen-2.5-32b"),
            new P("deepseek", "DeepSeek", "https://api.deepseek.com/v1", false,
                    "deepseek-chat", "deepseek-reasoner"),
            new P("mistral", "Mistral", "https://api.mistral.ai/v1", false,
                    "mistral-large-latest", "mistral-small-latest", "open-mistral-nemo"),
            new P("together", "Together AI", "https://api.together.xyz/v1", false,
                    "meta-llama/Llama-3.3-70B-Instruct-Turbo", "Qwen/Qwen2.5-72B-Instruct-Turbo"),
            new P("ollama", "مزود محلي (Ollama)", "http://localhost:11434/v1", false,
                    "llama3.1", "qwen2.5", "mistral"),
            new P("custom", "مخصص", "", true)
    };

    public static P get(String id) {
        for (P p : ALL) {
            if (p.id.equals(id)) return p;
        }
        return ALL[0];
    }

    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (P p : ALL) out.add(p.name);
        return out;
    }

    public static int indexOf(String id) {
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].id.equals(id)) return i;
        }
        return 0;
    }
}
