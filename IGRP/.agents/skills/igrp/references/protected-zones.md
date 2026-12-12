# Protected code blocks in generated IGRP controllers

IGRP Studio regenerates controller code outside its protected blocks. Never place custom logic in generator-owned regions, even when the Java compiles.

```java
public class MyPageController extends Controller {
    public Response actionIndex() throws IOException, IllegalArgumentException, IllegalAccessException {
        MyPage model = new MyPage();          // generated: leave as is
        model.load();
        MyPageView view = new MyPageView();
        /*----#start-code(index)----*/
        // your code for actionIndex goes here
        /*----#end-code----*/
        view.setModel(model);                 // generated: leave as is
        return this.renderView(view);
    }
/*----#start-code(custom_actions)----*/
    // helpers shared by several actions
/*----#end-code----*/
}
```

- Code added to `actionIndex` goes inside `/*----#start-code(index)----*/ … /*----#end-code----*/`; code for `actionPesquisar` inside its `pesquisar` block, and so on.
- Leave the generated setup before the start marker and the render/return after the end marker unchanged.
- Custom imports only in `/*----#start-code(packages_import)----*/`.
- A helper goes in `custom_actions` only when several actions use it; logic for one action stays in that action's block.
- `/*----#gen-example … ----#gen-example */` blocks are generated samples; they are replaced on regeneration.
- Before finishing, read the diff and check that every custom line sits inside the right markers.
