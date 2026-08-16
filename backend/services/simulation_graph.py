import os
import random
import matplotlib.pyplot as plt
import networkx as nx


# Create graphs folder automatically
os.makedirs("graphs", exist_ok=True)


def create_packet_graph(total_packets, delivered_packets, dropped_packets):

    labels = ["Delivered", "Dropped"]
    values = [delivered_packets, dropped_packets]

    plt.figure(figsize=(6,5))

    plt.bar(labels, values)

    plt.title("Packet Delivery Simulation")
    plt.xlabel("Packet Status")
    plt.ylabel("Number of Packets")

    plt.savefig("graphs/packet_drop.png")

    plt.close()


def create_pie_chart(delivered_packets, dropped_packets):

    labels = ["Delivered", "Dropped"]

    values = [delivered_packets, dropped_packets]

    plt.figure(figsize=(5,5))

    plt.pie(
        values,
        labels=labels,
        autopct="%1.1f%%",
        startangle=90
    )

    plt.title("Packet Delivery Rate")

    plt.savefig("graphs/delivery_rate.png")

    plt.close()


def create_delay_graph(routing):

    hops = []

    delays = []

    for i, hop in enumerate(routing):

        hops.append(f"Hop {i+1}")
        delays.append(hop["delay"])

    plt.figure(figsize=(7,4))

    plt.plot(hops, delays, marker="o")

    plt.title("Delay at Each Hop")

    plt.xlabel("Hop")

    plt.ylabel("Delay (Seconds)")

    plt.grid(True)

    plt.savefig("graphs/delay_graph.png")

    plt.close()


def create_network_diagram(routing):

    G = nx.DiGraph()

    for hop in routing:

        G.add_edge(hop["from"], hop["to"])

    plt.figure(figsize=(8,6))

    pos = nx.spring_layout(G, seed=20)

    nx.draw(
        G,
        pos,
        with_labels=True,
        node_size=2500,
        font_size=10,
        arrows=True
    )

    plt.title("Offline MANET Routing")

    plt.savefig("graphs/network_route.png")

    plt.close()


def generate_simulation(message):

    phones = [
        "Victim Phone",
        "Nearby Phone 1",
        "Nearby Phone 2",
        "Nearby Phone 3",
        "Gateway Phone",
        "FastAPI Server"
    ]

    routing = []

    total_packets = 5

    dropped_packets = random.randint(0, 2)

    delivered_packets = total_packets - dropped_packets

    ttl = 5

    drop_done = False

    for i in range(len(phones)-1):

        status = "SUCCESS"

        if dropped_packets > 0 and not drop_done and random.random() < 0.5:

            status = "DROPPED"

            drop_done = True

        routing.append({

            "from": phones[i],

            "to": phones[i+1],

            "status": status,

            "delay": round(random.uniform(0.4, 2.0), 2),

            "ttl_remaining": ttl-i

        })

    delivery_rate = round((delivered_packets/total_packets)*100,2)

    create_packet_graph(
        total_packets,
        delivered_packets,
        dropped_packets
    )

    create_pie_chart(
        delivered_packets,
        dropped_packets
    )

    create_delay_graph(routing)

    create_network_diagram(routing)

    return {

        "message": message,

        "total_packets": total_packets,

        "delivered_packets": delivered_packets,

        "dropped_packets": dropped_packets,

        "delivery_rate": delivery_rate,

        "routing": routing,

        "graphs":{

            "packet_graph":"graphs/packet_drop.png",

            "delivery_chart":"graphs/delivery_rate.png",

            "delay_graph":"graphs/delay_graph.png",

            "network_diagram":"graphs/network_route.png"

        }

    }