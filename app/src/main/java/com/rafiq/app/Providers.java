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
        /** أسرع موديل عند المزود — الافتراضي المقترح. */
        public final String fast;

        P(String id, String name, String baseUrl, String fast, boolean custom, String... fallback) {
            this.id = id;
            this.name = name;
            this.baseUrl = baseUrl;
            this.fast = fast;
            this.custom = custom;
            this.fallback = fallback;
        }
    }

    public static final P[] ALL = new P[]{
            new P("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4.1-mini", false,
                    "gpt-4.1-mini", "gpt-4o-mini", "gpt-4o", "gpt-4.1", "o4-mini"),
            new P("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai",
                    "gemini-2.5-flash", false,
                    "gemini-2.5-flash", "gemini-2.0-flash", "gemini-2.5-pro"),
            new P("openrouter", "OpenRouter", "https://openrouter.ai/api/v1",
                    "google/gemini-2.5-flash", false,
                    "google/gemini-2.5-flash", "openai/gpt-4.1-mini", "anthropic/claude-3.5-sonnet",
                    "meta-llama/llama-3.3-70b-instruct"),
            new P("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.1-8b-instant", false,
                    "llama-3.1-8b-instant", "llama-3.3-70b-versatile", "qwen-2.5-32b"),
            new P("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", false,
                    "deepseek-chat", "deepseek-reasoner"),
            new P("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-small-latest", false,
                    "mistral-small-latest", "open-mistral-nemo", "mistral-large-latest"),
            new P("together", "Together AI", "https://api.together.xyz/v1",
                    "meta-llama/Llama-3.3-70B-Instruct-Turbo", false,
                    "meta-llama/Llama-3.3-70B-Instruct-Turbo", "Qwen/Qwen2.5-72B-Instruct-Turbo"),
            new P("ollama", "مزود محلي (Ollama)", "http://localhost:11434/v1", "llama3.1", false,
                    "llama3.1", "qwen2.5", "mistral"),
            new P("custom", "مخصص", "", "", true)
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
