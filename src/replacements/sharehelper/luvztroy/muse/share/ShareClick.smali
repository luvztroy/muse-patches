.class public final Lluvztroy/muse/share/ShareClick;
.super LX/76F;
.implements Lkotlin/jvm/functions/Function0;
.source ""

.field private final action:I
.field private final session:Ljava/lang/String;

.method public constructor <init>(ILjava/lang/String;)V
    .locals 1
    const/4 v0, 0x0
    invoke-direct {p0, v0}, LX/76F;-><init>(I)V
    iput p1, p0, Lluvztroy/muse/share/ShareClick;->action:I
    iput-object p2, p0, Lluvztroy/muse/share/ShareClick;->session:Ljava/lang/String;
    return-void
.end method

.method public invoke()Ljava/lang/Object;
    .locals 2
    iget v0, p0, Lluvztroy/muse/share/ShareClick;->action:I
    iget-object v1, p0, Lluvztroy/muse/share/ShareClick;->session:Ljava/lang/String;
    invoke-static {v0, v1}, Lluvztroy/muse/share/SharePicker;->onAction(ILjava/lang/String;)V
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
