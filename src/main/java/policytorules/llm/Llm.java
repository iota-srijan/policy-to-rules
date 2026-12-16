package policytorules.llm;

import java.util.List;

/** Anything that can answer a chat. Tests use a scripted fake; experiments use Ollama. */
public interface Llm {

    /** One chat message: role is "system", "user" or "assistant". */
    record Message(String role, String content) {}

    /** Returns the assistant's reply text. The reply is asked to be a JSON object. */
    String chat(List<Message> messages, int seed) throws Exception;

    String name();
}
