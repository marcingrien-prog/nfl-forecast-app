package pl.nflforecastlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class PerformancePanel {
    private static final Locale PL = new Locale("pl", "PL");
    private static final int HIT = Color.rgb(61, 233, 142);
    private static final int MISS = Color.rgb(255, 100, 106);
    private static final String HIT_LABEL = "✓ Trafiony";
    private static final String MISS_LABEL = "✕ Nietrafiony";
    private static final int PAGE_SIZE = 24;
    private String season;
    private int source = -1;
    private int limit = PAGE_SIZE;

    void render(Activity ctx,LinearLayout content,JSONObject report,LinearLayout header,Runnable redraw){
        Broadcast ui=new Broadcast(ctx);
        LeaguePanels panels=new LeaguePanels(ctx,content);
        if(report==null){
            panels.cover(6,"TRAFNOŚĆ","—","Brak raportu",165);
            content.addView(header);
            ui.note(content,"Raport pojawi się po synchronizacji.",Ui.MUTED);
            return;
        }
        java.util.Map<String,?> log = ctx.getSharedPreferences("private_predictions_v1", Context.MODE_PRIVATE).getAll();
        java.time.Instant now = java.time.Instant.now();
        JSONObject first = DeviceReport.build(report, log, "", now);
        JSONObject last = DeviceReport.build(report, log, DeviceReport.LAST, now);
        JSONObject[] optionsData = {last, first, report};
        if (source < 0 || optionsData[source] == null) {
            source = settled(last) ? 0 : settled(first) ? 1 : 2;
            season = null;
        }
        LinearLayout filters=Ui.column(ctx);
        String[] labels={"Ostatni typ","Pierwszy typ","Baza"};
        if (first != null || last != null) {
            LinearLayout menu=Ui.row(ctx);
            menu.setBackgroundColor(Ui.PANEL);
            for (int i=0;i<3;i++) {
                if(optionsData[i]==null)continue;
                final int choice=i;
                TextView button=ui.font(labels[i],17,Ui.WHITE);
                button.setGravity(Gravity.CENTER);
                button.setSelected(source==i);
                button.setTextColor(source==i ? Ui.MINT : Ui.WHITE);
                if (source==i) button.setBackground(Arena.underline(ctx));
                button.setOnClickListener(v -> {
                    source=choice;
                    season=null;
                    limit=PAGE_SIZE;
                    redraw.run();
                });
                menu.addView(button,new LinearLayout.LayoutParams(0,ui.dp(48),i==2?.7f:1f));
            }
            filters.addView(menu);
        }
        report = optionsData[source];
        String hint = source==2 ? "Model bazowy bez SPLOT i korekt. W play-offach zapisujemy każdy mecz osobno."
                : (source==0 ? "Ostatni" : "Pierwszy") + " zapis na tym telefonie przed meczem. Zależy od czasu odświeżenia i wczytanych głosów.";
        if(first==null && last==null)hint+=" Typy telefonu pojawią się po zapisaniu prognoz przed meczem i powiązaniu ich z raportem.";
        JSONObject seasons = report.optJSONObject("seasons");
        JSONObject summary = report.optJSONObject("summary");
        JSONArray games = report.optJSONArray("games");
        if (seasons == null || summary == null || games == null) return;

        ArrayList<String> years = new ArrayList<>();
        seasons.keys().forEachRemaining(years::add);
        years.sort(Collections.reverseOrder());
        if (season == null) season = years.isEmpty() ? "" : years.get(0);
        if (!season.isEmpty() && !seasons.has(season)) season = "";
        if (years.size() > 1) {
            ArrayList<String> options = new ArrayList<>();
            options.add("Wszystkie sezony");
            for (String year : years) options.add("Sezon " + year);
            TextView select = action(ctx, (season.isEmpty() ? options.get(0) : "Sezon " + season) + "  ▾");
            select.setOnClickListener(v -> new AlertDialog.Builder(ctx).setTitle("Wybierz sezon")
                    .setItems(options.toArray(new String[0]), (dialog, index) -> {
                        season = index == 0 ? "" : years.get(index - 1);
                        limit = PAGE_SIZE;
                        redraw.run();
                    }).show());
            select.setGravity(Gravity.CENTER);
            filters.addView(select);
        }
        JSONObject selected = season.isEmpty() ? summary : seasons.optJSONObject(season);
        if (selected == null) return;
        int hits=selected.optInt("hit"),misses=selected.optInt("miss"),pending=selected.optInt("pending");
        int completed=selected.optInt("completed"),counted=hits+misses;
        int withoutPick=selected.optInt("tie")+selected.optInt("no_pick");
        double accuracy=selected.optDouble("accuracy");
        String rate=counted>0&&Double.isFinite(accuracy)?String.format(PL,"%.1f%%",100*accuracy):"—";
        String year=season.isEmpty()?"Wszystkie sezony":"Sezon "+season;
        panels.cover(6,"TRAFNOŚĆ",rate,labels[source]+"   /   "+year,166);
        if(counted>0){
            View bar=new View(ctx);
            bar.setBackground(Arena.bar(hits/(double)counted,false,HIT,MISS));
            content.addView(bar,new LinearLayout.LayoutParams(-1,ui.dp(7)));
        }else ui.note(content,"Czekamy na rozliczenie typów",Ui.MUTED);
        panels.stats(new String[]{"TRAFIONE","BŁĘDNE","OCZEKUJĄ"},
                new String[]{""+hits,""+misses,""+pending},new int[]{HIT,MISS,Broadcast.ICE});
        content.addView(filters);
        String sample="Zakończone  "+completed+"    /    Ocenione  "+counted;
        if(withoutPick>0)sample+="    /    Bez oceny  "+withoutPick;
        ui.line(content,sample,16,Ui.WHITE,34);
        LinearLayout card=Ui.column(ctx);
        if (source!=2 && selected.optInt("strong")>0) {
            Ui.gap(card,ctx,8);
            int strong=selected.optInt("strong");
            card.addView(Ui.text(ctx,"Szanse od 65%   ·   "+(strong-selected.optInt("strong_miss"))+" z "+strong+" trafień",14,Ui.WHITE,true));
        }
        if(card.getChildCount()>0)content.addView(card);
        content.addView(header);
        LinearLayout detail=Ui.column(ctx);
        ui.note(detail,hint,Ui.MUTED);
        fold(ctx,content,"Jak liczymy trafność?",detail);
        if (completed > 0) {
            LinearLayout extra=Ui.column(ctx);
            Ui.gap(extra, ctx, 6);
            int count=selected.optInt("paired");
            if (source!=2 && count>0) {
                int fixed=selected.optInt("fixed"), lost=selected.optInt("lost");
                int before=selected.optInt("base_hits");
                extra.addView(Ui.text(ctx,"Te same mecze  ·  "+count,15,Ui.WHITE,true));
                extra.addView(Ui.text(ctx,"Baza "+before+" trafień    →    Telefon "+(before+fixed-lost),14,Ui.WHITE,false));
                extra.addView(Ui.text(ctx,"Zmiany typu   +"+fixed+" poprawionych    −"+lost+" utraconych",14,Ui.MINT,true));
                Ui.gap(extra,ctx,6);
            }
            double mae = selected.optDouble("point_mae");
            double brier = selected.optDouble("brier");
            if (Double.isFinite(mae)) extra.addView(Ui.text(ctx,
                    String.format(PL, "Średni błąd punktów: %.1f pkt na drużynę", mae), 14, Ui.WHITE, false));
            if (Double.isFinite(brier)) extra.addView(Ui.text(ctx,
                    String.format(PL, source==2 ? "Brier %.3f · z remisami" : "Brier %.3f · szanse telefonu bez remisów", brier), 13, Ui.MUTED, false));
            int pairs=selected.optInt("pairs96");
            if (source!=2 && pairs>0) {
                Ui.gap(extra,ctx,10);
                extra.addView(Ui.text(ctx,"Korekta punktowa  ·  "+pairs+" spotkań",15,Ui.WHITE,true));
                extra.addView(Ui.text(ctx,"Standard "+selected.optInt("classic_hits")+" trafień   →   Test "+selected.optInt("candidate_hits"),14,Ui.WHITE,false));
                extra.addView(Ui.text(ctx,"Poprawione "+selected.optInt("fixed96")+"    •    Utracone "+selected.optInt("lost96"),14,Ui.MINT,true));
                int withoutVotes = selected.optInt("without_votes");
                if (withoutVotes > 0) {
                    extra.addView(Ui.text(ctx, "W tym bez SPLOT  ·  " + withoutVotes
                            + "    ✓ +" + selected.optInt("fixed_without_votes")
                            + "    ✕ −" + selected.optInt("lost_without_votes"), 13, Ui.MUTED, false));
                }
                extra.addView(Ui.text(ctx,String.format(PL,"Brier %.4f  →  %.4f",
                        selected.optDouble("b0")/pairs,selected.optDouble("b1")/pairs),13,Ui.MUTED,false));
            }
            int trials=selected.optInt("tested");
            if (source!=2 && trials>0) {
                Ui.gap(extra,ctx,8);
                extra.addView(Ui.text(ctx,"Test rozkładu błędów <65%  ·  "+trials+" meczów",14,Ui.WHITE,true));
                extra.addView(Ui.text(ctx,String.format(PL,"Brier bazy %.4f  ·  test %.4f",
                        selected.optDouble("loss_base")/trials,selected.optDouble("loss_trial")/trials),13,Ui.MUTED,false));
                extra.addView(Ui.text(ctx,"Niższy wynik jest lepszy. Test nie zmienia typów.",13,Ui.MUTED,false));
            }
            addComponentSummary(ctx, extra, selected.optJSONObject("component_comparison"));
            if(extra.getChildCount()>1) fold(ctx,content,"Błędy i porównanie modeli",extra);
        }
        Ui.gap(content,ctx,5);
        String checked = report.optString("checked_utc", "");
        if (!checked.isEmpty()) content.addView(Ui.text(ctx, "Raport z " + MainActivity.snapshotDate(checked) + (report.optBoolean("supplemented") ? "  ·  uzupełniony o wyniki" : ""),
                12, Ui.MUTED, false));
        Ui.gap(content, ctx, 12);
        if (selected.optInt("games") == 0) {
            content.addView(Ui.text(ctx, "Archiwum zapełni się po zapisaniu kolejnej prognozy przed meczem.", 15, Ui.MUTED, false));
            return;
        }
        ui.title(content,"Rozliczenie spotkań");
        int shown = 0;
        // Settled games come first. Preserve the feed's newest-first order within each group.
        for (boolean settled : new boolean[]{true, false}) {
            for (int i = 0; i < games.length() && shown < limit; i++) {
                JSONObject game = games.optJSONObject(i);
                if (game == null || game.has("home_score") != settled
                        || (!season.isEmpty() && !season.equals(game.optString("season")))) continue;
                content.addView(gameCard(ctx, game));
                Ui.gap(content, ctx, 10);
                shown++;
            }
        }
        if (shown < selected.optInt("games")) {
            TextView more = action(ctx, "Pokaż więcej spotkań");
            more.setOnClickListener(v -> {
                limit += PAGE_SIZE;
                redraw.run();
            });
            content.addView(more);
        }
    }

    private static boolean settled(JSONObject report) {
        return report != null && report.optJSONObject("summary").optInt("completed")>0;
    }

    private LinearLayout gameCard(Activity ctx, JSONObject game) {
        LinearLayout card = card(ctx);
        LinearLayout heading = Ui.row(ctx);
        boolean settled=game.has("home_score") && game.has("away_score");
        String title = game.optString("away_team") + (settled ? "  "+game.optInt("away_score")+" – "+game.optInt("home_score")+"  " : " – ") + game.optString("home_team");
        Broadcast ui=new Broadcast(ctx);
        int size=ui.dp(35);
        heading.addView(Arena.helmet(ctx,game.optString("away_team"),true,35),size,size);
        heading.addView(ui.font(title,19,Ui.WHITE),new LinearLayout.LayoutParams(0,size,1));
        heading.addView(Arena.helmet(ctx,game.optString("home_team"),false,35),size,size);
        String status = game.optString("status");
        String label;
        int color = Ui.MUTED;
        switch (status) {
            case "hit": label = HIT_LABEL; color = HIT; break;
            case "miss": label = MISS_LABEL; color = MISS; break;
            case "tie": label = "Remis"; break;
            case "no_pick": label = "Bez typu"; break;
            case "unmatched": label = "Brak rozliczenia"; break;
            default: label = "Oczekuje"; break;
        }
        TextView badge = Ui.text(ctx, label, 14, color, true);
        badge.setGravity(Gravity.END);
        heading.addView(Blitz.fit(badge,10,15,0),new LinearLayout.LayoutParams(ui.dp(92),-2));
        card.addView(heading);
        Ui.gap(card, ctx, 7);
        double homeProb = game.optDouble("prob_home");
        if (game.has("phone")) {
            String actual=game.optString("phone");
            card.addView(Ui.text(ctx,"Typ  ·  "+actual+(game.optBoolean("active96")?"   •   Korekta":game.optBoolean("voted")?"   •   SPLOT":"   •   Model"),15,Ui.WHITE,true));
        } else if (Double.isFinite(homeProb)) {
            String side = game.optString(homeProb > 0.5 ? "home_team" : "away_team");
            String tip = homeProb == 0.5 ? "Typ: równe szanse (50%)"
                    : String.format(PL, "Typ: %s • %.1f%%", side, 100 * Math.max(homeProb, 1 - homeProb));
            card.addView(Ui.text(ctx, tip, 14, Ui.WHITE, false));
        }
        LinearLayout extra=Ui.column(ctx);
        if (game.has("phone")) {
            boolean host=game.optString("phone").equals(game.optString("home_team"));
            double base=game.optDouble("base");
            extra.addView(Ui.text(ctx,"Zapis na telefonie  ·  "+MainActivity.snapshotDate(game.optString("observed")),13,Ui.MUTED,false));
            String odds=String.format(PL,"Szanse %s w modelu  ·  %.1f%%",game.optString("phone"),100*(host?base:1-base));
            if(base!=homeProb) odds+=String.format(PL," → %.1f%% po korektach",100*(host?homeProb:1-homeProb));
            extra.addView(Ui.text(ctx,odds,14,Ui.WHITE,false));
            if(game.has("classic96"))extra.addView(Ui.text(ctx,"Standard  "+game.optString("classic96")+"   •   Test  "+game.optString("alternative96"),14,Ui.MUTED,false));
            if (base!=.5 && host!=(base>.5)) extra.addView(Ui.text(ctx,"Bazowy typ  ·  "+game.optString(base>.5?"home_team":"away_team"),14,Ui.MUTED,false));
        }
        double away=game.optDouble("away_points"), home=game.optDouble("home_points");
        if(Double.isFinite(away) && Double.isFinite(home))
            extra.addView(Ui.text(ctx,String.format(PL,"Prognoza punktów  %.1f – %.1f",away,home),14,Ui.WHITE,false));
        if(settled)addComponentResults(ctx,extra,game);
        String period=game.optInt("week")+". kolejka · "+game.optInt("season");
        if(extra.getChildCount()>0)fold(ctx,card,period+" · Szczegóły",extra);
        else card.addView(Ui.text(ctx,period,13,Ui.MUTED,false));
        return card;
    }

    private static void addComponentSummary(Context ctx, LinearLayout content, JSONObject comparison) {
        if (comparison == null) return;
        int comparable = comparison.optInt("comparable");
        if (comparable == 0) return;
        Ui.gap(content, ctx, 12);
        LinearLayout models = card(ctx);
        models.addView(Ui.text(ctx, "Elo i model sytuacyjny", 17, Ui.WHITE, true));
        Ui.gap(models, ctx, 5);
        String hits = "Elo: " + comparison.optInt("elo_hits") + " z " + comparable
                + " • Sytuacyjny: " + comparison.optInt("situational_hits") + " z " + comparable;
        models.addView(Ui.text(ctx, hits, 14, Ui.WHITE, false));
        int disagreements = comparison.optInt("disagreements");
        if (disagreements > 0) {
            Ui.gap(models, ctx, 7);
            models.addView(Ui.text(ctx, "Gdy wskazali różnych zwycięzców", 13, Ui.MUTED, true));
            models.addView(Ui.text(ctx, "Elo: " + comparison.optInt("elo_disagreement_hits") + " z "
                    + disagreements + " • Sytuacyjny: " + comparison.optInt("situational_disagreement_hits")
                    + " z " + disagreements, 14, Ui.MINT, false));
        }
        content.addView(models);
    }

    private static void addComponentResults(Context ctx, LinearLayout card, JSONObject game) {
        JSONObject components = game.optJSONObject("components");
        if (components == null) return;
        JSONObject elo = components.optJSONObject("elo");
        JSONObject situational = components.optJSONObject("situational");
        if (elo == null && situational == null) return;
        Ui.gap(card, ctx, 8);
        if (elo != null && situational != null) {
            boolean eloHit = "hit".equals(elo.optString("status"));
            boolean situationHit = "hit".equals(situational.optString("status"));
            String title;
            if ("tie".equals(game.optString("status"))) title = "Remis • bez oceny typów";
            else if (eloHit && situationHit) title = "Trafiły oba modele";
            else if (eloHit) title = "Rację miało Elo";
            else if (situationHit) title = "Rację miał model sytuacyjny";
            else title = "Żaden model nie trafił";
            card.addView(Ui.text(ctx, title, 14, "tie".equals(game.optString("status")) ? Ui.MUTED : eloHit || situationHit ? HIT : MISS, true));
        }
        addComponentLine(ctx, card, game, elo, "Elo");
        addComponentLine(ctx, card, game, situational, "Model sytuacyjny");
        Ui.gap(card, ctx, 7);
    }

    private static void addComponentLine(Context ctx, LinearLayout card, JSONObject game,
                                         JSONObject model, String name) {
        if (model == null) return;
        String pick = model.optString("pick");
        double p = model.optDouble("prob_home");
        String forecast = ("home".equals(pick) || "away".equals(pick)) && Double.isFinite(p)
                ? String.format(PL, "%s %.1f%%", game.optString(pick + "_team"), 100 * Math.max(p, 1 - p))
                : "bez typu";
        String status = model.optString("status");
        String prefix = name + ": " + forecast;
        TextView line = Ui.text(ctx, prefix, 13, Ui.MUTED, false);
        if ("hit".equals(status) || "miss".equals(status)) {
            boolean hit = "hit".equals(status);
            android.text.SpannableString text = new android.text.SpannableString(
                    prefix + "  " + (hit ? HIT_LABEL : MISS_LABEL));
            text.setSpan(new android.text.style.ForegroundColorSpan(hit ? HIT : MISS),
                    prefix.length() + 2, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            line.setText(text);
        }
        card.addView(line);
    }

    private static LinearLayout card(Context ctx) {
        LinearLayout card = Ui.column(ctx);
        card.setBackgroundColor(Ui.PANEL);
        int inset = Ui.dp(ctx, 9);
        card.setPadding(inset, inset, inset, inset);
        return card;
    }

    private static void fold(Context ctx,LinearLayout parent,String label,LinearLayout extra){
        TextView button=action(ctx,label+"  ▾");
        button.setContentDescription(label+". Rozwiń");
        extra.setVisibility(android.view.View.GONE);
        button.setOnClickListener(v->{
            boolean open=extra.getVisibility()!=android.view.View.VISIBLE;
            extra.setVisibility(open?android.view.View.VISIBLE:android.view.View.GONE);
            button.setText(label+(open?"  ▴":"  ▾"));
            button.setContentDescription(label+(open?". Zwiń":". Rozwiń"));
        });
        parent.addView(button);
        parent.addView(extra);
        Ui.divider(parent,ctx);
    }

    private static TextView action(Context ctx, String label) {
        TextView view=Ui.text(ctx,label,16,Ui.MINT,true);
        view.getPaint().setTextSkewX(-.11f);
        view.setBackgroundColor(Ui.PANEL);
        view.setPadding(Ui.dp(ctx,9),0,Ui.dp(ctx,9),0);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setMinHeight(Ui.dp(ctx, 48));
        view.setFocusable(true);
        return view;
    }
}
