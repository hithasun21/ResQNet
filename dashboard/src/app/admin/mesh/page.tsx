import MainLayout from "@/components/layout/MainLayout";
import MeshOverview from "@/components/mesh/MeshOverview";
import MeshTopology from "@/components/mesh/MeshTopology";
import NodeTable from "@/components/mesh/NodeTable";

export default function AdminMeshPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Header */}
        <div>
          <h1 className="text-4xl font-bold">
            Mesh Network
          </h1>

          <p className="text-gray-500 mt-2">
            Monitor connected devices, gateways, and
            peer-to-peer communication across the ResQNet network.
          </p>
        </div>

        {/* Mesh Overview */}
        <MeshOverview />

        {/* Network Topology */}
        <MeshTopology />

        {/* Connected Nodes */}
        <NodeTable />

      </div>
    </MainLayout>
  );
}