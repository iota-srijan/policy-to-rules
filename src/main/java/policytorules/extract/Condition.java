package policytorules.extract;

/** The three ways of asking the LLM that the experiment compares. */
public enum Condition {
    /** Template definitions and the policy only. */
    ZERO_SHOT(false, false),
    /** Plus two worked examples (policies not in the test set). */
    FEW_SHOT(true, false),
    /**
     * Few-shot, and every rule must quote the sentence it comes from. A plain Java check then drops
     * any rule whose quote is not really in the policy text (no extra LLM call).
     */
    FEW_SHOT_QUOTED(true, true);

    public final boolean examples;
    public final boolean quotes;

    Condition(boolean examples, boolean quotes) {
        this.examples = examples;
        this.quotes = quotes;
    }
}
