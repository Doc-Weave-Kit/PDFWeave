package io.github.docweavekit.pdf;

import java.util.*;
import static io.github.docweavekit.pdf.PdfOutput.*;

/** Only destinations, outline metadata and unique late-bound forms survive a page. */
final class Navigation {
    private final PdfWeave pdf;
    final List<Heading> entries=new ArrayList<>();
    final Map<String,Double> positions=new HashMap<>();
    private final Map<String,Map<Integer,Integer>> references=new LinkedHashMap<>();
    private int committed;
    Navigation(PdfWeave pdf) { this.pdf=pdf; }

    void record(Heading heading,double top) {
        if (positions.putIfAbsent(heading.key,top)!=null)
            throw new IllegalArgumentException("Duplicate destination "+heading.key);
        entries.add(heading);
    }
    void commit(int page) {
        while (committed<entries.size()) pdf.addAnchor(entries.get(committed++).key,page);
    }
    int reference(String key,int slots) {
        return references.computeIfAbsent(key,k->new HashMap<>()).computeIfAbsent(slots,n->pdf.out.reserve());
    }
    private void resolve() {
        if (references.isEmpty()) return;
        int font=pdf.out.object("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>");
        references.forEach((key,forms)->{
            pdf.out.checkpoint();
            int page=key==null ? pdf.pages.size() : Collections.binarySearch(pdf.pages,pdf.anchors.get(key))+1;
            String digits=Integer.toString(page);
            forms.forEach((slots,id)->{
                if (page<1 || digits.length()>slots) throw new IllegalArgumentException("Invalid page reference width for "+key);
                String ops="BT /N 1 Tf "+n((slots-digits.length())*.6)+" 0 Td ("+digits+") Tj ET";
                pdf.out.stream(id,"/Type /XObject /Subtype /Form /BBox [0 -0.3 "+n(slots*.6)+
                        " 1] /Resources << /Font << /N "+ref(font)+" >> >>",bytes(ops),false);
            });
        });
    }
    private final class Node {
        final int id=pdf.out.reserve();
        final Heading heading;
        final List<Node> children=new ArrayList<>();
        int descendants;
        Node(Heading heading) { this.heading=heading; }
        void write(Node parent,int index) {
            pdf.out.checkpoint();
            String body="/Type /Outlines";
            if (parent!=null) {
                body="/Title "+str(heading.title)+" /Parent "+ref(parent.id)+" /Dest "+str(heading.key);
                if (index>0) body+=" /Prev "+ref(parent.children.get(index-1).id);
                if (index+1<parent.children.size()) body+=" /Next "+ref(parent.children.get(index+1).id);
            }
            for (int i=0;i<children.size();i++) {
                Node child=children.get(i);
                child.write(this,i);
                descendants+=child.descendants+1;
            }
            if (!children.isEmpty())
                body+=" /First "+ref(children.get(0).id)+" /Last "+ref(children.get(children.size()-1).id)+" /Count "+descendants;
            pdf.out.object(id,"<< "+body+" >>");
        }
    }
    String finish() {
        resolve();
        Deque<Node> path=new ArrayDeque<>();
        for (Heading h:entries) if (h.outline) {
            if (path.isEmpty()) path.push(new Node(null));
            while (path.size()>1 && path.peek().heading.level>=h.level) path.pop();
            Node child=new Node(h);
            path.peek().children.add(child);
            path.push(child);
        }
        if (path.isEmpty()) return "";
        Node root=path.getLast();
        root.write(null,0);
        return " /Outlines "+ref(root.id);
    }
}
