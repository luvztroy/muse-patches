# Muse 21 (21.0.0.9.138, versionCode 1062601612) adaptation of jsonhooks20.
# Unchanged body: onActivityResult is added new, refs resolve on 21.
.class public Lcom/facebook/aura/main/AuraMainActivity;
.super Landroidx/appcompat/app/AppCompatActivity;

.method public onActivityResult(IILandroid/content/Intent;)V
    .locals 0

    invoke-static {p0, p1, p2, p3}, Lcom/facebook/aura/settings/internal/mcdebug/AuraMCDebugJsonBridge;->onActivityResult(Landroid/app/Activity;IILandroid/content/Intent;)V

    invoke-super {p0, p1, p2, p3}, Landroidx/appcompat/app/AppCompatActivity;->onActivityResult(IILandroid/content/Intent;)V

    return-void
.end method
