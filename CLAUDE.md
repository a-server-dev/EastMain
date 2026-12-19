# EastMain

- Wiki（PlugWiki）連携を触るときは、先に curl -s http://alphabbs.net:8080/ai-guide.md で最新の指示書を全文読み、それに従う（PlugWikiClient.java の版もその手順で確かめる。指示書に増えた機能は .plugwiki-features と比べて、使うか聞く）。src/main/resources/wiki/ の .md を直す・足す前には、毎回その指示書の「人の編集を取り込む」を行う。コードを変えて Wiki の説明と食い違ったら、毎回、直す文を提案するか依頼者に聞く
