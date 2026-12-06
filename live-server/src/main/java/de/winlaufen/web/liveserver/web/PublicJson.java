package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.CurrentFinish;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.StartListMember;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.StartListRow;
import de.winlaufen.web.contract.StartListSourceInfo;
import de.winlaufen.web.contract.ClockSample;
import de.winlaufen.web.liveserver.state.ChainStatus;
import de.winlaufen.web.liveserver.state.ClockMeasurement;
import de.winlaufen.web.liveserver.state.PublishedStartList;
import de.winlaufen.web.liveserver.state.PublishedState;

import java.time.Instant;
import java.util.List;

/**
 * Public browser wire format. It carries exactly the published state and the presentation config;
 * source host, output targets, endpoints and credentials are never part of it.
 *
 * <p>Wire strings are passed through unchanged; only JSON control characters are escaped.
 */
public final class PublicJson {

    private PublicJson() { }

    /**
     * Version of the read API's own envelope. It is not the contract schema version and not the
     * product version: it changes only if this JSON shape ever stops being backwards compatible.
     */
    public static final int API_VERSION = 1;

    /**
     * Generic read API: the current state for external consumers, small enough to poll often.
     *
     * <p>Deliberately a superset of {@link #state}, because the web viewer bootstraps from this
     * same endpoint before its WebSocket is up. Everything added here is additive; the fields the
     * viewer reads keep their names and meaning.
     *
     * <p>The start list appears here only as metadata. Its entries would make a frequently polled
     * endpoint carry thousands of rows that change a few times a day; they are served by
     * {@link #apiStartList} instead.
     */
    public static String apiState(String channelId, PublishedState published,
                                  PublishedStartList startList, Instant generatedAt) {
        return "{\"apiVersion\":" + API_VERSION
                + ",\"type\":\"snapshot\""
                + ",\"channelId\":" + quote(channelId)
                + ",\"streamId\":" + nullable(published.streamId())
                + ",\"sourceRevision\":" + published.sourceRevision()
                + ",\"publicationRevision\":" + published.publicationRevision()
                + ",\"time\":" + time(published, generatedAt)
                + ",\"connection\":" + connection(published)
                + ",\"startList\":" + startListMetadata(startList)
                + ",\"state\":" + canonical(published.state())
                + ",\"presentation\":" + presentation(published.presentation())
                + "}";
    }

    /**
     * Generic read API: the complete current start list.
     *
     * <p>It carries the competition time and the connection status of the moment the request was
     * answered, taken from the live competition state — never from the state that happened to be
     * current when the start list was published. A start list changes a few times a day and the
     * clock runs continuously; freezing the clock into the start list would hand a consumer a time
     * that is hours old without any sign of it.
     *
     * <p>Entry order is the published order, which is the import order. Nothing is sorted and no
     * participant id is invented; the source has none.
     */
    public static String apiStartList(String channelId, PublishedState published,
                                      PublishedStartList startList, Instant generatedAt) {
        return "{\"apiVersion\":" + API_VERSION
                + ",\"type\":\"startlist\""
                + ",\"channelId\":" + quote(channelId)
                + ",\"streamId\":" + nullable(published.streamId())
                + ",\"time\":" + time(published, generatedAt)
                + ",\"connection\":" + connection(published)
                + "," + startListFacts(startList)
                + ",\"sources\":" + startListSources(startList)
                + ",\"competitionInfo\":" + competitionInfo(startList)
                + ",\"entries\":" + startListEntries(startList)
                + "}";
    }

    /**
     * #158: the file of the entries and, if different, the competition file of the tender data. A
     * bridge sends them only when a competition file is involved; otherwise the one file is the
     * last import, whose time is not known here.
     */
    private static String startListSources(PublishedStartList startList) {
        if (!startList.present()) {
            return "[]";
        }
        List<StartListSourceInfo> sources = startList.sources() != null ? startList.sources()
                : List.of(new StartListSourceInfo(startList.source(), startList.sourceLabel(), null));
        StringBuilder out = new StringBuilder("[");
        for (StartListSourceInfo source : sources) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append("{\"source\":").append(quote(source.source()))
                    .append(",\"sourceLabel\":").append(quote(source.sourceLabel()))
                    .append(",\"importedAt\":").append(nullable(source.importedAt()))
                    .append('}');
        }
        return out.append(']').toString();
    }

    /**
     * Everything about time, in one block, identical on both endpoints.
     *
     * <p>Six different questions live here and are deliberately not merged:
     *
     * <ul>
     *   <li>{@code competitionTime} — what WinLaufen reports, carried through as the string it
     *       sent. Not a timestamp: no date, no zone, and nothing turns it into one.
     *   <li>{@code competitionTimeZone} and {@code competitionTimeZoneSource} — the zone in which
     *       that string was read as a time of day to form the differences below, and how that zone
     *       was arrived at. {@code APPLICATION_DEFAULT} means nobody configured one and
     *       Sprecher-Web's own default for WinLaufen applies.
     *   <li>{@code clockChangedAt} — since when the competition time has this value. Not a
     *       staleness measure: the value may legitimately stand still.
     *   <li>{@code clockSampleRevision} — how many clock telegrams the bridge has processed on this
     *       stream. This is what rises while a standing competition time does not.
     *   <li>{@code bridge} and {@code liveServer} — two independent measurements of the same
     *       sample, each with what is known about its own reference.
     *   <li>{@code apiGeneratedAt} — the reading of this live server's clock while answering.
     * </ul>
     *
     * <p>Nothing here is corrected, chosen or combined. Both differences stand side by side and the
     * consumer decides what, if anything, to do with them.
     */
    private static String time(PublishedState published, Instant generatedAt) {
        ClockSample sample = published.state().clockSample();
        return "{\"competitionTime\":" + nullable(published.state().clock())
                + ",\"competitionTimeZone\":" + (sample == null ? "null" : nullable(sample.competitionTimeZone()))
                + ",\"competitionTimeZoneSource\":"
                + (sample == null ? "null" : quote(sample.competitionTimeZoneSource().name()))
                + ",\"clockChangedAt\":" + instant(published.clockChangedAtEpochMilli())
                + ",\"clockSampleRevision\":" + (sample == null ? "null" : Long.toString(sample.revision()))
                + ",\"bridge\":" + bridgeMeasurement(sample)
                + ",\"liveServer\":" + liveServerMeasurement(published.liveServerMeasurement())
                + ",\"apiGeneratedAt\":" + quote(generatedAt.toString())
                + "}";
    }

    /**
     * What the bridge measured when it processed the telegram.
     *
     * <p>{@code systemTimeAtReceipt} is the reading of the bridge machine's own clock, not a
     * verified instant — that machine may be minutes off. {@code referenceStatus} says what is
     * known about it, and an {@code UNVERIFIED} status is a normal, usable answer, not a fault.
     *
     * <p>{@code competitionMinusReferenceMs} is a measured difference, never an established clock
     * error. WinLaufen sends a time of day with second resolution and nothing reveals when within
     * that second it switched, when the telegram was built and sent, or how long the transport
     * took. What the number states is only this: the value in this telegram against the reading of
     * this measuring point when it processed it.
     */
    private static String bridgeMeasurement(ClockSample sample) {
        if (sample == null) {
            return "null";
        }
        return "{\"systemTimeAtReceipt\":" + nullable(sample.systemTimeAtReceipt())
                + ",\"competitionMinusReferenceMs\":" + number(sample.competitionMinusReferenceMs())
                + ",\"referenceStatus\":" + quote(sample.referenceStatus().name())
                + ",\"referenceSource\":" + quote(sample.referenceSource().name())
                + "}";
    }

    /** The same measurement taken here, when that sample arrived. */
    private static String liveServerMeasurement(ClockMeasurement measurement) {
        if (!measurement.present()) {
            return "null";
        }
        return "{\"systemTimeAtReceipt\":" + instant(measurement.systemTimeAtReceiptEpochMilli())
                + ",\"competitionMinusReferenceMs\":" + number(measurement.competitionMinusReferenceMs())
                + ",\"referenceStatus\":" + quote(measurement.referenceStatus().name())
                + ",\"referenceSource\":" + quote(measurement.referenceSource().name())
                + "}";
    }

    private static String number(Long value) {
        return value == null ? "null" : Long.toString(value);
    }

    private static String instant(long epochMilli) {
        return epochMilli > 0 ? quote(Instant.ofEpochMilli(epochMilli).toString()) : "null";
    }

    /**
     * Where the delivery chain stands. A consumer must never have to infer this from the presence
     * of a competition time or of results: both are the last known copy and stay readable while
     * the source is gone.
     *
     * <p>{@code winlaufen} is what the bridge reported about its own source. While
     * {@code bridge} is not {@code CONNECTED} it is the last known value rather than a current
     * one — without a bridge nobody can observe WinLaufen — and {@code status} says so.
     *
     * <p>{@code lastUpdateAt} is when this live server last accepted anything from the bridge. It
     * is the one honest measure of "data is still flowing", because the competition time may stand
     * still with a healthy source, and because a silently dead ingest connection keeps
     * {@code bridge} looking connected until the WebSocket supervision notices.
     */
    private static String connection(PublishedState published) {
        return "{\"status\":" + quote(published.chainStatus().name())
                + ",\"winlaufen\":" + quote(published.reportedSourceHealth().name())
                + ",\"bridge\":" + quote(published.bridgeLinkConnected() ? "CONNECTED" : "DISCONNECTED")
                + ",\"fresh\":" + (published.chainStatus() == ChainStatus.CONNECTED)
                + ",\"stateAvailable\":" + published.available()
                + ",\"lastUpdateAt\":" + instant(published.lastUpdateAtEpochMilli())
                + "}";
    }

    private static String startListMetadata(PublishedStartList startList) {
        return "{" + startListFacts(startList) + "}";
    }

    /**
     * What is known about the current stock, used identically by both endpoints so they can never
     * disagree.
     *
     * <p>Without a start list, {@code source} and {@code sourceLabel} are null rather than a
     * value. The bridge has to put something in those fields even when it states "I have no start
     * list", and reporting that filler would tell a consumer a file format and an origin for a
     * stock that does not exist.
     */
    private static String startListFacts(PublishedStartList startList) {
        boolean present = startList.present();
        return "\"present\":" + present
                + ",\"originStreamId\":" + nullable(startList.streamId())
                + ",\"generation\":" + startList.generation()
                + ",\"source\":" + (present ? quote(startList.source()) : "null")
                + ",\"sourceLabel\":" + (present ? quote(startList.sourceLabel()) : "null")
                + ",\"entryCount\":" + startList.entries().size()
                + ",\"classCount\":" + startList.classCount();
    }

    public static String state(PublishedState published) {
        return "{\"type\":\"snapshot\""
                + ",\"publicationRevision\":" + published.publicationRevision()
                + ",\"state\":" + canonical(published.state())
                + ",\"presentation\":" + presentation(published.presentation())
                + "}";
    }

    /**
     * The published start list as its own browser message.
     *
     * <p>It is not part of {@link #state} on purpose: that message travels with every clock
     * telegram, and a start list has thousands of entries. Browsers receive this one on connect
     * and whenever an import was published.
     *
     * <p>{@code generation} is the bridge's import counter, carried through for display and
     * diagnosis. {@code publicationRevision} is this live server's own ordering of what a browser
     * has already seen; the two are different things and are never compared with each other.
     */
    public static String startList(PublishedStartList published) {
        return "{\"type\":\"startlist\""
                + ",\"publicationRevision\":" + published.publicationRevision()
                + ",\"generation\":" + published.generation()
                + ",\"source\":" + quote(published.source())
                + ",\"sourceLabel\":" + quote(published.sourceLabel())
                + ",\"entries\":" + startListEntries(published)
                + "}";
    }

    /** #158: the tender data of the competition file, as the read API publishes them. */
    private static String competitionInfo(PublishedStartList startList) {
        return startList.present() && startList.competitionInfo() != null
                ? ContractJson.write(startList.competitionInfo()) : "null";
    }

    /**
     * The entries themselves, shared by the browser message and the read API so both can never
     * describe a participant differently. The field names are the canonical ones; there is no
     * participant id because the source does not have one.
     */
    private static String startListEntries(PublishedStartList published) {
        StringBuilder entries = new StringBuilder("[");
        for (StartListRow row : published.entries()) {
            if (entries.length() > 1) {
                entries.append(',');
            }
            entries.append("{\"bib\":").append(quote(row.bib()))
                    .append(",\"className\":").append(quote(row.className()))
                    .append(",\"startTime\":").append(quote(row.startTime()))
                    .append(",\"heatStartTimes\":").append(heatStartTimes(row.heatStartTimes()))
                    .append(",\"lastName\":").append(quote(row.lastName()))
                    .append(",\"firstName\":").append(quote(row.firstName()))
                    .append(",\"club\":").append(quote(row.club()))
                    .append(",\"association\":").append(quote(row.association()))
                    .append(",\"course\":").append(quote(row.course()))
                    .append(",\"birthYear\":").append(quote(row.birthYear()))
                    .append(",\"gender\":").append(quote(row.gender()))
                    .append(",\"nation\":").append(quote(row.nation()))
                    .append(",\"teamName\":")
                    .append(row.teamName() == null ? "null" : quote(row.teamName()))
                    .append(",\"members\":").append(members(row.members()))
                    .append(",\"computed\":").append(computed(row.computed()))
                    .append('}');
        }
        return entries.append(']').toString();
    }

    /**
     * #189: start times per heat, index = {@code roundOrHeat}; {@code []} when the source has none
     * or the bridge is older than the field. An empty value stays {@code ""} at its index.
     */
    private static String heatStartTimes(List<String> times) {
        StringBuilder out = new StringBuilder("[");
        for (String time : times == null ? List.<String>of() : times) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append(quote(time));
        }
        return out.append(']').toString();
    }

    /** #158: fields calculated from the competition file; a bridge leaves the list out when none. */
    private static String computed(List<String> computed) {
        StringBuilder out = new StringBuilder("[");
        for (String field : computed == null ? List.<String>of() : computed) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append(quote(field));
        }
        return out.append(']').toString();
    }

    /** Team members of one entry; {@code null} when an older bridge did not supply the field. */
    private static String members(List<StartListMember> members) {
        if (members == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder("[");
        for (StartListMember member : members) {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append("{\"position\":").append(member.position())
                    .append(",\"firstName\":").append(quote(member.firstName()))
                    .append(",\"lastName\":").append(quote(member.lastName()))
                    .append(",\"club\":").append(quote(member.club()))
                    .append('}');
        }
        return out.append(']').toString();
    }

    /**
     * First event of {@code /api/v1/events} (#93): the revisions this stream starts from. A
     * consumer reads the state per REST after every {@code hello}, also after a reconnect.
     */
    public static String eventHello(String channelId, PublishedState published, PublishedStartList startList) {
        return "{\"apiVersion\":" + API_VERSION
                + ",\"channelId\":" + quote(channelId)
                + ",\"streamId\":" + nullable(published.streamId())
                + ",\"publicationRevision\":" + published.publicationRevision()
                + ",\"sourceRevision\":" + published.sourceRevision()
                + ",\"startList\":{\"publicationRevision\":" + startList.publicationRevision()
                + ",\"generation\":" + startList.generation() + "}"
                + "}";
    }

    /** A new publication of the state: only revisions, never the state itself. */
    public static String eventState(PublishedState published) {
        return "{\"publicationRevision\":" + published.publicationRevision()
                + ",\"sourceRevision\":" + published.sourceRevision()
                + ",\"streamId\":" + nullable(published.streamId())
                + "}";
    }

    /** A new publication of the start list; the entries stay with {@code /api/v1/startlist}. */
    public static String eventStartList(PublishedStartList startList) {
        return "{\"publicationRevision\":" + startList.publicationRevision()
                + ",\"generation\":" + startList.generation()
                + ",\"originStreamId\":" + nullable(startList.streamId())
                + "}";
    }

    /**
     * Sign of life for the browser link, deliberately without any state.
     *
     * <p>A browser cannot tell a silent live server from a quiet competition: a dead TCP
     * connection never reports itself, and WebSocket ping/pong is invisible to page scripts. The
     * published state is no substitute either — while the WinLaufen source is down the bridge
     * publishes nothing at all. This message is the only thing the viewer can time out on.
     */
    public static String heartbeat() {
        return "{\"type\":\"heartbeat\"}";
    }

    public static String runtime(int webSocketPort) {
        return "{\"webSocketPort\":" + webSocketPort
                + ",\"webSocketPath\":" + quote(LiveWebSocketServer.BROWSER_PATH) + "}";
    }

    private static String canonical(CanonicalState state) {
        return "{\"health\":" + quote(state.sourceHealth().name())
                + ",\"clock\":" + nullable(state.clock())
                + ",\"competition\":" + competition(state.competition())
                + ",\"currentFinish\":" + finish(state.currentFinish())
                + ",\"finishHistory\":" + de.winlaufen.web.contract.ContractJson.write(state.finishHistory())
                + ",\"message\":" + nullable(state.message())
                + "}";
    }

    private static String presentation(PresentationConfig config) {
        return "{\"showClub\":" + config.showClub()
                + ",\"showAssociation\":" + config.showAssociation()
                + ",\"showNation\":" + config.showNation()
                + ",\"showShooting\":" + config.showShooting()
                + ",\"showPublicMessages\":" + config.showPublicMessages()
                // #193: the event as the bridge resolved it; null when none of its values is set, so a
                // reader can tell "nothing set" from a live server that does not know the field.
                + ",\"event\":" + (config.event() == null ? "null"
                        : de.winlaufen.web.contract.ContractJson.write(config.event()))
                + "}";
    }

    private static String competition(Competition competition) {
        if (competition == null) {
            return "null";
        }
        StringBuilder classes = new StringBuilder("[");
        for (CompetitionClass item : competition.classes()) {
            if (classes.length() > 1) {
                classes.append(',');
            }
            classes.append("{\"index\":").append(item.index())
                    .append(",\"name\":").append(quote(item.name()))
                    .append(",\"roundsOrTeamSize\":").append(item.roundsOrTeamSize())
                    .append(",\"snapshot\":").append(snapshot(item.snapshot()))
                    .append(",\"rounds\":").append(rounds(item.rounds()))
                    .append('}');
        }
        return "{\"type\":" + quote(competition.type())
                + ",\"evaluationMode\":" + competition.evaluationMode()
                + ",\"classCount\":" + competition.classCount()
                + ",\"winSpringenPosition\":" + competition.winSpringenPosition()
                + ",\"roundOrHeat\":" + competition.roundOrHeat()
                + ",\"classes\":" + classes.append(']')
                + "}";
    }

    /** {@code null} when an older bridge did not supply round tables, never an empty list. */
    private static String rounds(List<ClassSnapshot> rounds) {
        if (rounds == null) {
            return "null";
        }
        StringBuilder tables = new StringBuilder("[");
        for (ClassSnapshot round : rounds) {
            if (tables.length() > 1) {
                tables.append(',');
            }
            tables.append(snapshot(round));
        }
        return tables.append(']').toString();
    }

    private static String snapshot(ClassSnapshot snapshot) {
        if (snapshot == null) {
            return "null";
        }
        StringBuilder rows = new StringBuilder("[");
        for (List<String> row : snapshot.rows()) {
            if (rows.length() > 1) {
                rows.append(',');
            }
            rows.append(strings(row));
        }
        return "{\"revision\":" + snapshot.sourceRevision()
                + ",\"roundOrHeat\":" + snapshot.roundOrHeat()
                + ",\"headers\":" + strings(snapshot.headers())
                + ",\"rows\":" + rows.append(']')
                + "}";
    }

    private static String finish(CurrentFinish finish) {
        if (finish == null) {
            return "null";
        }
        return "{\"classIndex\":" + finish.classIndex()
                + ",\"rowIndex\":" + finish.rowIndex()
                + ",\"snapshotRevision\":" + finish.snapshotSourceRevision()
                + "}";
    }

    private static String strings(List<String> values) {
        StringBuilder result = new StringBuilder("[");
        for (String value : values) {
            if (result.length() > 1) {
                result.append(',');
            }
            result.append(quote(value));
        }
        return result.append(']').toString();
    }

    static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    // Escape C0 controls and the JS line terminators U+2028/U+2029.
                    if (character < 32 || character == 0x2028 || character == 0x2029) {
                        out.append(String.format("\\u%04x", (int) character));
                    } else {
                        out.append(character);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    private static String nullable(String value) {
        return value == null ? "null" : quote(value);
    }
}
